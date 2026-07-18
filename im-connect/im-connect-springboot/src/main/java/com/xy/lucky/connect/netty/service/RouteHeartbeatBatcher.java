package com.xy.lucky.connect.netty.service;

import com.xy.lucky.connect.config.LogConstant;
import com.xy.lucky.connect.config.properties.NettyProperties;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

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
    private final ArrayBlockingQueue<byte[]> queue;
    private final AtomicBoolean running = new AtomicBoolean();
    private final AtomicLong accepted = new AtomicLong();
    private final AtomicLong rejected = new AtomicLong();
    private final AtomicLong refreshed = new AtomicLong();
    private final AtomicLong failedBatches = new AtomicLong();
    private volatile Thread worker;

    public RouteHeartbeatBatcher(StringRedisTemplate redisTemplate, NettyProperties properties) {
        this.redisTemplate = redisTemplate;
        this.properties = properties;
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
    public boolean refresh(byte[] routeKey) {
        if (routeKey == null || !running.get()) {
            return false;
        }
        if (queue.offer(routeKey)) {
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
        List<byte[]> batch = new ArrayList<>(batchSize);
        while (running.get() || !queue.isEmpty()) {
            try {
                byte[] first = queue.poll(flushMillis, TimeUnit.MILLISECONDS);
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
    private void collectUntilDeadline(List<byte[]> batch, int batchSize, long flushMillis)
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
            byte[] next = queue.poll(remaining, TimeUnit.NANOSECONDS);
            if (next == null) {
                return;
            }
            batch.add(next);
        }
    }

    void flushBatch(List<byte[]> batch) {
        if (batch.isEmpty()) {
            return;
        }
        long ttlSeconds = Math.max(1L, properties.getRouteTtlSeconds());
        try {
            redisTemplate.executePipelined((RedisCallback<Object>) connection -> {
                for (byte[] key : batch) {
                    connection.keyCommands().expire(key, ttlSeconds);
                }
                return null;
            });
            refreshed.addAndGet(batch.size());
        } catch (RuntimeException failure) {
            long total = failedBatches.incrementAndGet();
            if (total <= 10 || total % 1000 == 0) {
                log.warn("批量续期 Redis 路由失败，交由 TTL 兜底: batch={}, failedBatches={}, error={}",
                        batch.size(), total, failure.getMessage());
            }
        }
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
}
