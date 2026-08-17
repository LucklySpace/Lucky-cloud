package com.xy.lucky.connect.netty.service;

import com.xy.lucky.connect.config.LogConstant;
import com.xy.lucky.connect.config.properties.NettyProperties;
import com.xy.lucky.core.enums.RouteWriteMode;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 将心跳产生的 Redis 路由续期从 Netty EventLoop 剥离，并以 pipeline 批量提交。
 *
 * <p>入队严格非阻塞：Redis 抖动时宁可由较长的路由 TTL 兜底，也不能阻塞百万连接共用的
 * EventLoop。队列元素直接复用 Channel 上预编码的路由 key，不在每次心跳创建 String/byte[]。</p>
 */
@Slf4j(topic = LogConstant.HeartBeat)
@Component
public class RouteHeartbeatBatcher {

    private final StringRedisTemplate redisTemplate;
    private final NettyProperties properties;
    private final ArrayBlockingQueue<RouteHeartbeatKeys> queue;
    private final AtomicBoolean running = new AtomicBoolean();

    @Value("${lucky.im.route.write-mode:STRING_ONLY}")
    private RouteWriteMode writeMode = RouteWriteMode.STRING_ONLY;

    private final AtomicLong accepted = new AtomicLong();
    private final AtomicLong rejected = new AtomicLong();
    private final AtomicLong refreshed = new AtomicLong();
    private final AtomicLong failedBatches = new AtomicLong();
    private final AtomicLong backfillRequested = new AtomicLong();
    /** Hash 侧续期发现字段缺失时的回填入口；测试可为 null（不回填）。 */
    private final RouteBackfiller backfiller;
    private volatile Thread worker;

    public RouteHeartbeatBatcher(StringRedisTemplate redisTemplate, NettyProperties properties) {
        this(redisTemplate, properties, null);
    }

    @Autowired
    public RouteHeartbeatBatcher(StringRedisTemplate redisTemplate, NettyProperties properties,
                                 RouteBackfiller backfiller) {
        this.redisTemplate = redisTemplate;
        this.properties = properties;
        this.backfiller = backfiller;
        this.queue = new ArrayBlockingQueue<>(Math.max(1, properties.getHeartbeatRefreshQueueCapacity()));
    }

    @PostConstruct
    public void start() {
        if (running.compareAndSet(false, true)) {
            worker = Thread.ofPlatform()
                    .name("route-heartbeat-batcher")
                    .daemon(true)
                    .start(this::runLoop);
        }
    }

    /** Netty EventLoop 调用；该方法绝不等待 Redis 或队列空间。 */
    public boolean refresh(RouteHeartbeatKeys routeKeys) {
        if (routeKeys == null || !running.get()) {
            return false;
        }
        if (queue.offer(routeKeys)) {
            accepted.incrementAndGet();
            return true;
        }
        long total = rejected.incrementAndGet();
        if (total <= 10 || total % 10_000 == 0) {
            log.warn("心跳路由续期队列已满，交由 TTL 兜底: rejected={}, queue={}", total, queue.size());
        }
        return false;
    }

    private void runLoop() {
        int batchSize = Math.max(1, properties.getHeartbeatRefreshBatchSize());
        long flushMillis = Math.max(1L, properties.getHeartbeatRefreshFlushIntervalMs());
        List<RouteHeartbeatKeys> batch = new ArrayList<>(batchSize);
        while (running.get() || !queue.isEmpty()) {
            try {
                RouteHeartbeatKeys first = queue.poll(flushMillis, TimeUnit.MILLISECONDS);
                if (first == null) {
                    continue;
                }
                batch.add(first);
                collectUntilDeadline(batch, batchSize, flushMillis);
                flushBatch(batch);
            } catch (InterruptedException interrupted) {
                if (running.get()) {
                    Thread.currentThread().interrupt();
                    log.warn("心跳路由续期线程意外中断");
                    return;
                }
            } finally {
                batch.clear();
            }
        }
    }

    /**
     * 从首条消息开始给队列一个完整聚合窗口。旧逻辑首条到达后立刻 drain，在均匀心跳下经常只取到
     * 一条，退化为一次心跳一次 pipeline；这里持续等待到批次满或窗口到期。
     */
    private void collectUntilDeadline(List<RouteHeartbeatKeys> batch, int batchSize, long flushMillis)
            throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(flushMillis);
        while (batch.size() < batchSize) {
            queue.drainTo(batch, batchSize - batch.size());
            if (batch.size() >= batchSize) {
                return;
            }
            long remaining = deadline - System.nanoTime();
            if (remaining <= 0L) {
                return;
            }
            RouteHeartbeatKeys next = queue.poll(remaining, TimeUnit.NANOSECONDS);
            if (next == null) {
                return;
            }
            batch.add(next);
        }
    }

    void flushBatch(List<RouteHeartbeatKeys> batch) {
        if (batch.isEmpty()) {
            return;
        }
        long ttlSeconds = Math.max(1L, properties.getRouteTtlSeconds());
        // 按 write-mode 续期：旧 String 键走 EXPIRE，新 Hash 桶字段走 HEXPIRE（Redis 7.4）。双写时两者都续。
        boolean renewString = writeMode.writesString();
        boolean renewHash = writeMode.writesHash();
        try {
            List<Object> results = redisTemplate.executePipelined((RedisCallback<Object>) connection -> {
                for (RouteHeartbeatKeys keys : batch) {
                    if (renewString) {
                        connection.keyCommands().expire(keys.legacyKey(), ttlSeconds);
                    }
                    if (renewHash) {
                        connection.hashCommands().hExpire(keys.bucketKey(), ttlSeconds, keys.field());
                    }
                }
                return null;
            });
            refreshed.addAndGet(batch.size());
            if (renewHash) {
                requestBackfillForMissingFields(batch, results, renewString);
            }
        } catch (RuntimeException failure) {
            long total = failedBatches.incrementAndGet();
            if (total <= 10 || total % 1000 == 0) {
                log.warn("批量续期 Redis 路由失败，交由 TTL 兜底: batch={}, failedBatches={}, error={}",
                        batch.size(), total, failure.getMessage());
            }
        }
    }

    /**
     * 按 pipeline 结果逐条对位：{@code HEXPIRE} 对不存在的字段返回 {@code -2}（连接仍在线而 Hash 侧无路由，
     * 典型是 write-mode 切到含 Hash 档位之前登录的存量连接）→ 交给 {@link RouteBackfiller} 从本节点连接重建补写。
     * 结果长度对不上（mock/驱动差异）时保守跳过，绝不误回填。
     */
    private void requestBackfillForMissingFields(List<RouteHeartbeatKeys> batch, List<Object> results, boolean renewString) {
        if (backfiller == null || results == null) {
            return;
        }
        int perEntry = renewString ? 2 : 1;
        if (results.size() < batch.size() * perEntry) {
            return;
        }
        for (int i = 0; i < batch.size(); i++) {
            Object hashResult = results.get(i * perEntry + (perEntry - 1));
            if (isFieldMissing(hashResult)) {
                backfillRequested.incrementAndGet();
                backfiller.backfillAsync(new String(batch.get(i).field(), StandardCharsets.UTF_8));
            }
        }
    }

    /** HEXPIRE 单字段返回 {@code [-2]}=字段不存在；驱动可能给 List 或裸数字，两种都认。 */
    private static boolean isFieldMissing(Object hashResult) {
        Object first = hashResult instanceof List<?> list && !list.isEmpty() ? list.get(0) : hashResult;
        return first instanceof Number n && n.longValue() == -2L;
    }

    @PreDestroy
    public void stop() {
        running.set(false);
        Thread current = worker;
        if (current != null) {
            current.interrupt();
            try {
                current.join(Math.max(1000L, properties.getHeartbeatRefreshFlushIntervalMs() * 2L));
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
        }
    }

    public int getQueueSize() {
        return queue.size();
    }

    public long getAccepted() {
        return accepted.get();
    }

    public long getRejected() {
        return rejected.get();
    }

    public long getRefreshed() {
        return refreshed.get();
    }

    public long getFailedBatches() {
        return failedBatches.get();
    }

    /** 心跳发现 Hash 侧路由字段缺失而触发回填的次数（监控/诊断）。 */
    public long getBackfillRequested() {
        return backfillRequested.get();
    }
}
