package com.xy.lucky.connect.redis;

import com.xy.lucky.connect.config.LogConstant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Collections;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 在线注册表 {@code im:user:{userId}} 的 per-user 分布式锁。
 *
 * <p><b>治什么</b>：登录写注册表与断连清理都是「GET → 改 drivers → SET」的 read-modify-write，
 * 原本无锁。同一用户多端<b>并发登录</b>（尤其分连不同 connect 节点）或重连风暴时，两个写各读到旧值、
 * 各加自己的 driver、后写覆盖先写 → <b>丢 driver</b> → 该端在注册表里消失、静默收不到实时消息。
 * 本锁把这段 RMW 串行化，消除 lost-update。</p>
 *
 * <p><b>为什么用锁而非改 Redis Hash</b>：注册表 JSON 是<b>跨服务共享</b>读结构（im-message 等按 JSON 读），
 * 改 Hash 会破坏所有读端、需多服务协同迁移。加锁保持格式不变、零读端影响，最小侵入。</p>
 *
 * <p>SET NX PX 抢锁 + Lua 安全释放（仅持有者可删）。取锁失败（极少：同用户高并发争用 / Redis 抖动）时
 * <b>降级为无锁执行</b>保可用——此时一致性与改造前相同、不会更糟，且 Redis 抖动下 RMW 自身也会失败，
 * 由路由 TTL 兜底。锁 TTL 短，持有者崩溃也会很快自动释放。</p>
 */
@Slf4j(topic = LogConstant.Redis)
@Component
@RequiredArgsConstructor
public class UserRouteLock {

    private static final String LOCK_PREFIX = "im:user:route:lock:";
    /** 安全释放：仅当值仍是自己写入的 token 才删，避免误删他人（或已超时重入者）的锁。 */
    private static final DefaultRedisScript<Long> RELEASE = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
            Long.class);

    private final StringRedisTemplate stringRedisTemplate;
    private final AtomicLong degraded = new AtomicLong();

    @Value("${lucky.im.connect.route-lock.ttl-ms:2000}")
    private long lockTtlMs;

    @Value("${lucky.im.connect.route-lock.max-wait-ms:200}")
    private long maxWaitMs;

    @Value("${lucky.im.connect.route-lock.retry-interval-ms:10}")
    private long retryIntervalMs;

    /**
     * 在 per-user 锁保护下执行注册表 RMW。取不到锁则降级为无锁执行（保可用）。
     *
     * @param userId 用户 ID（锁粒度）
     * @param rmw    对注册表的读-改-写操作
     */
    public void runExclusive(String userId, Runnable rmw) {
        if (userId == null || userId.isEmpty()) {
            rmw.run();
            return;
        }
        String key = LOCK_PREFIX + userId;
        String token = UUID.randomUUID().toString();
        boolean locked = acquire(key, token);
        if (!locked) {
            long total = degraded.incrementAndGet();
            if (total <= 10 || total % 1000 == 0) {
                log.warn("注册表锁取用失败，降级无锁执行(交由 TTL/最终一致兜底): userId={}, degraded={}", userId, total);
            }
        }
        try {
            rmw.run();
        } finally {
            if (locked) {
                release(key, token);
            }
        }
    }

    private boolean acquire(String key, String token) {
        Duration ttl = Duration.ofMillis(Math.max(100L, lockTtlMs));
        long deadline = System.nanoTime() + Duration.ofMillis(Math.max(0L, maxWaitMs)).toNanos();
        long intervalNanos = Duration.ofMillis(Math.max(1L, retryIntervalMs)).toNanos();
        while (true) {
            try {
                if (Boolean.TRUE.equals(stringRedisTemplate.opsForValue().setIfAbsent(key, token, ttl))) {
                    return true;
                }
            } catch (RuntimeException e) {
                // Redis 抖动：不阻塞登录/清理，直接降级
                return false;
            }
            if (System.nanoTime() >= deadline) {
                return false;
            }
            if (Thread.currentThread().isInterrupted()) {
                Thread.currentThread().interrupt();
                return false;
            }
            java.util.concurrent.locks.LockSupport.parkNanos(intervalNanos);
        }
    }

    private void release(String key, String token) {
        try {
            stringRedisTemplate.execute(RELEASE, Collections.singletonList(key), token);
        } catch (RuntimeException e) {
            // 释放失败无妨：锁 TTL 到期会自动释放
            log.debug("释放注册表锁失败(将由 TTL 兜底): key={}, err={}", key, e.getMessage());
        }
    }

    /** 降级次数（监控用）。 */
    public long getDegradedCount() {
        return degraded.get();
    }
}
