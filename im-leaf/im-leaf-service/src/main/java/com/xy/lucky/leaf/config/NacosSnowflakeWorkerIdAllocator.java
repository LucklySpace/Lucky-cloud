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
    // 分配到的 workerId（供 Snowflake / UID 使用）
    @Getter
    private volatile long workerId = -1L;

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
     * @throws RuntimeException 如果重试后仍无法分配
     */
    @PostConstruct
    public void allocateWorkerId() throws NacosException {
        RLock lock = redissonClient == null ? null : redissonClient.getLock(ALLOCATE_LOCK_KEY);
        boolean locked = false;
        try {
            if (lock != null) {
                locked = lock.tryLock(5, 30, java.util.concurrent.TimeUnit.SECONDS);
                if (!locked) {
                    throw new RuntimeException("Failed to acquire workerId allocation lock");
                }
            }
            allocateWorkerIdLocked();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Interrupted while allocating workerId", e);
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
                throw new RuntimeException("No available workerId (max 1024 machines supported)");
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
        throw new RuntimeException("Failed to allocate workerId after " + MAX_RETRIES + " retries");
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
            return true;
        }
        try {
            RBucket<String> bucket = redissonClient.getBucket(workerLeaseKey(candidateWorkerId));
            return Boolean.TRUE.equals(bucket.trySet(instanceId, WORKER_LEASE_SECONDS, TimeUnit.SECONDS));
        } catch (Exception e) {
            log.warn("Acquire workerId lease failed, workerId={}", candidateWorkerId, e);
            return false;
        }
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
        leaseRenewExecutor.scheduleWithFixedDelay(
                this::renewWorkerLease,
                WORKER_LEASE_RENEW_SECONDS,
                WORKER_LEASE_RENEW_SECONDS,
                TimeUnit.SECONDS
        );
    }

    private void renewWorkerLease() {
        long currentWorkerId = workerId;
        if (currentWorkerId < 0 || redissonClient == null) {
            return;
        }
        try {
            RBucket<String> bucket = redissonClient.getBucket(workerLeaseKey(currentWorkerId));
            String owner = bucket.get();
            if (instanceId.equals(owner)) {
                bucket.set(instanceId, WORKER_LEASE_SECONDS, TimeUnit.SECONDS);
            } else {
                log.error("WorkerId lease ownership lost, workerId={}, owner={}", currentWorkerId, owner);
            }
        } catch (Exception e) {
            log.warn("Renew workerId lease failed, workerId={}", currentWorkerId, e);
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
