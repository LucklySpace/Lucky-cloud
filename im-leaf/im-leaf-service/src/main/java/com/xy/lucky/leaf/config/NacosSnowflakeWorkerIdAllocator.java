package com.xy.lucky.leaf.config;

import com.alibaba.cloud.nacos.NacosConfigManager;
import com.alibaba.nacos.api.config.ConfigService;
import com.alibaba.nacos.api.exception.NacosException;
import com.xy.lucky.general.exception.GlobalException;
import com.xy.lucky.general.response.domain.ResultCode;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RBucket;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.LongSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 基于 Nacos 的 Snowflake 机器 ID 分配器。
 * <p>
 * 核心特性：
 * - 在 Spring 容器启动时 (@PostConstruct) 自动分配唯一 workerId，支持重试机制以处理并发冲突，确保高可用。
 * - 在容器销毁时 (@PreDestroy) 自动回收 workerId，支持重试以避免遗留 ID。
 * - 使用 Nacos 配置服务存储已用 ID 列表，实现分布式协调。
 * - 假设 NACOS_DATA_ID 专用于存储 snowflake.worker.used.ids 配置项。
 * - 支持最多 1024 台机器（workerId 范围 0-1023）。
 * - 高性能：分配和回收仅在生命周期钩子中执行，非热路径；重试机制快速收敛。
 * - 高并发：通过读取-修改-发布-验证循环处理并发更新冲突。
 * - 高可用：重试机制容忍临时 Nacos 故障或网络抖动；日志记录冲突和错误。
 */
@Slf4j
@Component
public class NacosSnowflakeWorkerIdAllocator {

    // Nacos 配置项常量，与 application.yml 保持一致
    private static final String NACOS_DATA_ID = "snowflake-worker-id-config";
    private static final String NACOS_GROUP = "DEFAULT_GROUP";
    private static final String USED_IDS_KEY = "snowflake.worker.used.ids";
    private static final String ALLOCATE_LOCK_KEY = "lock:leaf:snowflake:worker-id";
    private static final String WORKER_LEASE_KEY_PREFIX = "leaf:snowflake:worker:";
    private static final long WORKER_LEASE_SECONDS = 90L;
    private static final long WORKER_LEASE_RENEW_SECONDS = 30L;
    /**
     * 租约「安全裕度」：发号侧只在 now < 上次续租时刻 + (TTL - 裕度) 时才允许发号。
     * 即在 Redis 真正过期（可能被他实例抢走）之前，本实例就提前 {@value} 秒停止发号，
     * 用来吸收本机与 Redis 之间的时钟偏移、续租往返延迟与调度抖动。必须满足
     * 裕度 &lt; TTL - 续租间隔，才能容忍偶发单次续租失败而不误 fence。
     */
    private static final long LEASE_SAFETY_MARGIN_SECONDS = 15L;

    // 最大 workerId 值（10 位，支持 0-1023）
    private static final long MAX_WORKER_ID = 1023L;
    private static final Pattern USED_IDS_PATTERN =
            Pattern.compile("(?m)^\\s*" + Pattern.quote(USED_IDS_KEY) + "\\s*:\\s*(.*)$");

    // 重试参数：最大尝试次数和重试间隔（ms）
    private static final int MAX_RETRIES = 10;
    private static final long RETRY_DELAY_MS = 200L;
    // Nacos 配置服务（Spring 自动注入）
    private final ConfigService configService;
    @Autowired(required = false)
    private RedissonClient redissonClient;
    private final String instanceId = UUID.randomUUID().toString();
    private final ScheduledExecutorService leaseRenewExecutor = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread thread = new Thread(r, "leaf-worker-id-lease-renew");
        thread.setDaemon(true);
        return thread;
    });
    // 确保维护任务只被 scheduleWithFixedDelay 注册一次（重分配会再次触达 startLeaseRenewal）
    private final AtomicBoolean renewalScheduled = new AtomicBoolean(false);
    // 时钟（可注入便于单测租约过期/续租时序，无需真实 sleep）
    volatile LongSupplier clock = System::currentTimeMillis;
    // 分配到的 workerId（供 Snowflake / UID 使用）；被 fence 时回落到 -1
    @Getter
    private volatile long workerId = -1L;
    /**
     * 本实例租约「保证有效」的截止时刻（wall-clock ms）：只有 now &lt; 此值才允许发号。
     * 每次成功抢租/续租时前移；fence 时清零；无 Redis 的降级模式下为 {@link Long#MAX_VALUE}（无租约可失）。
     */
    private volatile long leaseGoodThroughMillis = 0L;

    @Autowired
    public NacosSnowflakeWorkerIdAllocator(ObjectProvider<NacosConfigManager> nacosConfigManagerProvider) {
        NacosConfigManager nacosConfigManager = nacosConfigManagerProvider.getIfAvailable();
        this.configService = nacosConfigManager == null ? null : nacosConfigManager.getConfigService();
    }

    NacosSnowflakeWorkerIdAllocator(NacosConfigManager nacosConfigManager) {
        this.configService = nacosConfigManager == null ? null : nacosConfigManager.getConfigService();
    }

    /**
     * 启动时分配 workerId：读取已用列表，找到可用 ID，更新配置，并验证以处理并发。
     *
     * @throws NacosException   如果 Nacos 操作失败
     * @throws IllegalStateException 如果重试后仍无法分配
     */
    @PostConstruct
    public void allocateWorkerId() throws NacosException {
        RLock lock = redissonClient == null ? null : redissonClient.getLock(ALLOCATE_LOCK_KEY);
        boolean locked = false;
        try {
            if (lock != null) {
                locked = lock.tryLock(5, 30, java.util.concurrent.TimeUnit.SECONDS);
                if (!locked) {
                    throw new IllegalStateException("Failed to acquire workerId allocation lock");
                }
            }
            allocateWorkerIdLocked();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while allocating workerId", e);
        } finally {
            if (locked && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    private void allocateWorkerIdLocked() throws NacosException {
        if (configService == null) {
            allocateWorkerIdByLeaseOnly();
            return;
        }
        for (int attempt = 0; attempt < MAX_RETRIES; attempt++) {


            // 读取当前配置
            String config = configService.getConfig(NACOS_DATA_ID, NACOS_GROUP, 5000L);

            // 解析已用 ID 列表
            List<Long> usedIds = filterActiveWorkerIds(normalizeUsedIds(parseUsedIds(config)));

            // 找到第一个可用 ID
            Long newId = findAvailableId(usedIds);
            if (newId == null) {
                throw new IllegalStateException("No available workerId (max 1024 machines supported)");
            }
            if (!acquireWorkerLease(newId)) {
                log.warn("WorkerId lease conflict detected, workerId={}, retrying...", newId);
                sleepQuietly(RETRY_DELAY_MS);
                continue;
            }

            // 创建新列表并排序
            List<Long> newUsedIds = new ArrayList<>(usedIds);
            newUsedIds.add(newId);
            newUsedIds = normalizeUsedIds(newUsedIds);

            // 构建新配置字符串
            String newUsedIdsStr = newUsedIds.stream().map(String::valueOf).collect(Collectors.joining(","));
            String newConfig = buildConfig(newUsedIdsStr);

            // 发布更新
            boolean published = configService.publishConfig(NACOS_DATA_ID, NACOS_GROUP, newConfig);
            if (!published) {
                releaseWorkerLease(newId);
                log.warn("Publish config failed when allocating workerId (attempt {}/{}), retrying...",
                        attempt + 1, MAX_RETRIES);
                sleepQuietly(RETRY_DELAY_MS);
                continue;
            }

            // 验证：重新读取并检查是否包含新 ID
            String verifyConfig = configService.getConfig(NACOS_DATA_ID, NACOS_GROUP, 5000L);
            List<Long> verifyUsedIds = parseUsedIds(verifyConfig);
            if (verifyUsedIds.contains(newId)) {
                this.workerId = newId;
                startLeaseRenewal();
                log.info("Allocated workerId: {} (used IDs: {})", workerId, newUsedIdsStr);
                return;
            }

            releaseWorkerLease(newId);
            log.warn("Allocation conflict detected (attempt {}/{}), retrying...", attempt + 1, MAX_RETRIES);
            sleepQuietly(RETRY_DELAY_MS);
        }
        throw new IllegalStateException("Failed to allocate workerId after " + MAX_RETRIES + " retries");
    }

    /**
     * 销毁时回收 workerId：读取列表，移除 ID，更新配置，并验证。
     *
     * @throws NacosException 如果 Nacos 操作失败（日志记录但不抛出，以避免影响 shutdown）
     */
    @PreDestroy
    public void releaseWorkerId() {
        if (workerId == -1L) {
            return; // 未分配，无需回收
        }
        RLock lock = redissonClient == null ? null : redissonClient.getLock(ALLOCATE_LOCK_KEY);
        boolean locked = false;
        try {
            if (lock != null) {
                locked = lock.tryLock(5, 30, java.util.concurrent.TimeUnit.SECONDS);
                if (!locked) {
                    log.error("Failed to acquire workerId release lock, workerId={}", workerId);
                    return;
                }
            }
            releaseWorkerIdLocked();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.error("Interrupted while releasing workerId {}", workerId, e);
        } finally {
            if (locked && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
            leaseRenewExecutor.shutdownNow();
            releaseWorkerLease(workerId);
        }
    }

    private void releaseWorkerIdLocked() {
        if (configService == null) {
            log.info("Released workerId lease only: {}", workerId);
            return;
        }
        for (int attempt = 0; attempt < MAX_RETRIES; attempt++) {
            try {
                // 读取当前配置
                String config = configService.getConfig(NACOS_DATA_ID, NACOS_GROUP, 5000L);

                // 解析已用 ID 列表
                List<Long> usedIds = normalizeUsedIds(parseUsedIds(config));
                if (!usedIds.contains(workerId)) {
                    log.info("workerId {} already released", workerId);
                    return;
                }

                // 创建新列表
                List<Long> newUsedIds = new ArrayList<>(usedIds);
                newUsedIds.removeIf(id -> id.equals(workerId));
                newUsedIds = normalizeUsedIds(newUsedIds);

                // 构建新配置字符串（空列表时保持键为空值）
                String newUsedIdsStr = newUsedIds.stream().map(String::valueOf).collect(Collectors.joining(","));
                String newConfig = buildConfig(newUsedIdsStr);

                // 发布更新
                boolean published = configService.publishConfig(NACOS_DATA_ID, NACOS_GROUP, newConfig);
                if (!published) {
                    log.warn("Publish config failed when releasing workerId {} (attempt {}/{}), retrying...",
                            workerId, attempt + 1, MAX_RETRIES);
                    sleepQuietly(RETRY_DELAY_MS);
                    continue;
                }

                // 验证：重新读取并检查是否移除
                String verifyConfig = configService.getConfig(NACOS_DATA_ID, NACOS_GROUP, 5000L);
                List<Long> verifyUsedIds = parseUsedIds(verifyConfig);
                if (!verifyUsedIds.contains(workerId)) {
                    log.info("Released workerId: {} (remaining used IDs: {})", workerId, newUsedIdsStr);
                    return;
                }

                log.warn("Release conflict detected (attempt {}/{}), retrying...", attempt + 1, MAX_RETRIES);
                sleepQuietly(RETRY_DELAY_MS);
            } catch (NacosException e) {
                log.error("Failed to release workerId {} (attempt {}/{})", workerId, attempt + 1, MAX_RETRIES, e);
                sleepQuietly(RETRY_DELAY_MS);
            }
        }
        log.error("Failed to release workerId {} after {} retries", workerId, MAX_RETRIES);
    }

    private void allocateWorkerIdByLeaseOnly() {
        if (redissonClient == null) {
            throw new GlobalException(ResultCode.LEAF_REGISTRY_UNAVAILABLE, "Nacos 与 Redis 均不可用，无法安全分配雪花 workerId");
        }
        for (int attempt = 0; attempt < MAX_RETRIES; attempt++) {
            for (long candidate = 0; candidate <= MAX_WORKER_ID; candidate++) {
                if (acquireWorkerLease(candidate)) {
                    this.workerId = candidate;
                    startLeaseRenewal();
                    log.info("Allocated workerId by Redis lease only: {}", workerId);
                    return;
                }
            }
            log.warn("No available Redis workerId lease (attempt {}/{}), retrying...", attempt + 1, MAX_RETRIES);
            sleepQuietly(RETRY_DELAY_MS);
        }
        throw new GlobalException(ResultCode.LEAF_WORKER_ID_UNAVAILABLE, "经 " + MAX_RETRIES + " 次重试仍无可用 Redis 租约 workerId");
    }

    /**
     * 解析配置字符串中的已用 ID 列表。
     *
     * @param config Nacos 配置内容
     * @return 已用 ID 列表（空列表如果无配置或键不存在）
     */
    private List<Long> parseUsedIds(String config) {
        if (config == null || config.isBlank()) {
            return new ArrayList<>();
        }
        Matcher matcher = USED_IDS_PATTERN.matcher(config);
        if (!matcher.find()) {
            return new ArrayList<>();
        }
        String idsStr = matcher.group(1);
        if (idsStr == null || idsStr.isBlank()) {
            return new ArrayList<>();
        }
        return Stream.of(idsStr.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(this::tryParseWorkerId)
                .filter(id -> id != null)
                .collect(Collectors.toList());
    }

    private Long tryParseWorkerId(String token) {
        try {
            long id = Long.parseLong(token);
            if (id < 0 || id > MAX_WORKER_ID) {
                log.warn("Ignore out-of-range workerId token: {}", token);
                return null;
            }
            return id;
        } catch (NumberFormatException ex) {
            log.warn("Ignore invalid workerId token: {}", token);
            return null;
        }
    }

    private List<Long> normalizeUsedIds(List<Long> ids) {
        return ids.stream()
                .distinct()
                .sorted(Long::compareTo)
                .collect(Collectors.toList());
    }

    /**
     * 在已用列表中找到第一个可用 ID。
     *
     * @param usedIds 已用 ID 列表
     * @return 可用 ID 或 null（如果全部分配）
     */
    private Long findAvailableId(List<Long> usedIds) {
        Set<Long> usedSet = new HashSet<>(usedIds);
        for (long i = 0; i <= MAX_WORKER_ID; i++) {
            if (!usedSet.contains(i)) {
                return i;
            }
        }
        return null;
    }

    List<Long> filterActiveWorkerIds(List<Long> usedIds) {
        if (redissonClient == null || usedIds == null || usedIds.isEmpty()) {
            return usedIds == null ? new ArrayList<>() : usedIds;
        }
        return usedIds.stream()
                .filter(this::hasActiveWorkerLease)
                .collect(Collectors.toList());
    }

    private boolean acquireWorkerLease(long candidateWorkerId) {
        if (redissonClient == null) {
            // 无 Redis 的降级模式：没有租约可失，发号永不 fence
            leaseGoodThroughMillis = Long.MAX_VALUE;
            return true;
        }
        try {
            // base 取在写 Redis 之前：保守估计有效期，宁可短算不可长算
            long base = clock.getAsLong();
            RBucket<String> bucket = redissonClient.getBucket(workerLeaseKey(candidateWorkerId));
            boolean acquired = Boolean.TRUE.equals(bucket.trySet(instanceId, WORKER_LEASE_SECONDS, TimeUnit.SECONDS));
            if (acquired) {
                leaseGoodThroughMillis = base + (WORKER_LEASE_SECONDS - LEASE_SAFETY_MARGIN_SECONDS) * 1000L;
            }
            return acquired;
        } catch (Exception e) {
            log.warn("Acquire workerId lease failed, workerId={}", candidateWorkerId, e);
            return false;
        }
    }

    /**
     * 发号闸门：仅当候选 workerId 正是本实例当前持有、且租约仍在「保证有效」窗口内时才允许发号。
     * 由 {@link com.xy.lucky.leaf.core.impl.SnowflakeIDGenImpl} 在 {@code nextId()} 内逐次调用，
     * 传入其已读到的当前时间戳，避免热路径重复读时钟。
     *
     * @param candidateWorkerId 发号器当前绑定的 workerId
     * @param nowMillis         调用方已取得的 wall-clock 毫秒
     * @return true 表示可发号；false 表示已被 fence（租约丢失/过期/被重分配），发号器应 fail-fast
     */
    public boolean isIssuable(long candidateWorkerId, long nowMillis) {
        return candidateWorkerId >= 0
                && candidateWorkerId == workerId
                && nowMillis < leaseGoodThroughMillis;
    }

    private boolean hasActiveWorkerLease(long candidateWorkerId) {
        try {
            RBucket<String> bucket = redissonClient.getBucket(workerLeaseKey(candidateWorkerId));
            return Boolean.TRUE.equals(bucket.isExists());
        } catch (Exception e) {
            log.warn("Check workerId lease failed, workerId={}", candidateWorkerId, e);
            return true;
        }
    }

    private void startLeaseRenewal() {
        if (redissonClient == null || workerId < 0) {
            return;
        }
        // 重分配流程会再次调用本方法；维护任务只能注册一次，否则 scheduleWithFixedDelay 会叠加多份
        if (!renewalScheduled.compareAndSet(false, true)) {
            return;
        }
        leaseRenewExecutor.scheduleWithFixedDelay(
                this::maintainLease,
                WORKER_LEASE_RENEW_SECONDS,
                WORKER_LEASE_RENEW_SECONDS,
                TimeUnit.SECONDS
        );
    }

    /**
     * 周期性租约维护任务（30s 一次）：续租、丢租检测与自愈重分配的调度壳。
     * <p>务必吞掉所有异常——{@code scheduleWithFixedDelay} 一旦任务抛出就会永久取消该任务，
     * 那样 fence 后再无人自愈，反而更糟。
     */
    private void maintainLease() {
        try {
            if (!renewOrDetectLoss()) {
                reacquireAfterFence();
            }
        } catch (Exception e) {
            log.error("Unexpected error during workerId lease maintenance", e);
        }
    }

    /**
     * 续租，或检测到租约丢失时 fence。
     *
     * @return true 表示租约健康（或处于可容忍的瞬时抖动窗口内）；false 表示本轮已 fence，需触发重分配。
     */
    boolean renewOrDetectLoss() {
        if (redissonClient == null) {
            return workerId >= 0;
        }
        long currentWorkerId = workerId;
        if (currentWorkerId < 0) {
            return false; // 已被 fence，交由重分配自愈
        }
        try {
            RBucket<String> bucket = redissonClient.getBucket(workerLeaseKey(currentWorkerId));
            long base = clock.getAsLong();
            String owner = bucket.get();
            if (instanceId.equals(owner)) {
                bucket.set(instanceId, WORKER_LEASE_SECONDS, TimeUnit.SECONDS);
                leaseGoodThroughMillis = base + (WORKER_LEASE_SECONDS - LEASE_SAFETY_MARGIN_SECONDS) * 1000L;
                return true;
            }
            // owner 变更或键已过期(owner==null)：租约确已易主，立即 fence，绝不能再发号
            log.error("WorkerId lease ownership lost, workerId={}, owner={} — fencing ID issuance and re-acquiring",
                    currentWorkerId, owner);
            fence();
            return false;
        } catch (Exception e) {
            // Redis 不可达：不能续租也不能贸然 fence。若已越过「保证有效」窗口，则租约随时可能被抢，主动 fence；
            // 否则容忍这次抖动，等下一周期再试（覆盖偶发单次续租失败）。
            long now = clock.getAsLong();
            if (now >= leaseGoodThroughMillis) {
                log.error("WorkerId lease validity lapsed under renew failure, workerId={} — fencing ID issuance",
                        currentWorkerId, e);
                fence();
                return false;
            }
            log.warn("Renew workerId lease failed within validity window, workerId={}; will retry next cycle",
                    currentWorkerId, e);
            return true;
        }
    }

    /**
     * 熔断发号：将 workerId 置回 -1 并清空有效期。此后 {@link #isIssuable} 恒为 false，
     * 发号器 {@code nextId()} 立即 fail-fast，直至成功重分配。
     */
    private void fence() {
        workerId = -1L;
        leaseGoodThroughMillis = 0L;
    }

    /**
     * fence 后自愈：复用整套分配流程重新抢一个 workerId（SET NX 保证与其他实例互斥，
     * 抢到的要么是空闲号、要么是另一个不冲突的号）。best-effort，失败则等下一维护周期再试。
     */
    private void reacquireAfterFence() {
        try {
            allocateWorkerId();
            if (workerId >= 0) {
                log.info("Re-acquired workerId after fence: {}", workerId);
            }
        } catch (Exception e) {
            log.warn("Re-acquire workerId after fence failed; will retry next maintenance cycle", e);
        }
    }

    private void releaseWorkerLease(long releasedWorkerId) {
        if (releasedWorkerId < 0 || redissonClient == null) {
            return;
        }
        try {
            RBucket<String> bucket = redissonClient.getBucket(workerLeaseKey(releasedWorkerId));
            if (instanceId.equals(bucket.get())) {
                bucket.delete();
            }
        } catch (Exception e) {
            log.warn("Release workerId lease failed, workerId={}", releasedWorkerId, e);
        }
    }

    private String workerLeaseKey(long id) {
        return WORKER_LEASE_KEY_PREFIX + id;
    }

    /**
     * 构建配置字符串。
     *
     * @param usedIdsStr 已用 ID 字符串（逗号分隔）
     * @return 格式化的配置内容
     */
    private String buildConfig(String usedIdsStr) {
        return USED_IDS_KEY + ": " + usedIdsStr;
    }

    /**
     * 静默睡眠（忽略中断）。
     *
     * @param millis 睡眠毫秒
     */
    private void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
    }
}
