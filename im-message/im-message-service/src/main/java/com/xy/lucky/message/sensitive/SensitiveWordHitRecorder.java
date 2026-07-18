package com.xy.lucky.message.sensitive;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.SmartLifecycle;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/** 消息热路径只做内存计数，后台合并后通过 Redis pipeline 批量写入命中统计。 */
@Slf4j
@Component
public class SensitiveWordHitRecorder implements SmartLifecycle {

    public static final String HIT_COUNT_KEY = "im:sensitive:hits";
    private static final long FLUSH_INTERVAL_SECONDS = 5L;
    private static final byte[] HIT_COUNT_KEY_BYTES = HIT_COUNT_KEY.getBytes(StandardCharsets.UTF_8);

    private final StringRedisTemplate redisTemplate;
    private final ConcurrentHashMap<String, AtomicLong> pending = new ConcurrentHashMap<>();
    private final AtomicBoolean running = new AtomicBoolean();
    private volatile ScheduledExecutorService scheduler;

    public SensitiveWordHitRecorder(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    /** 非阻塞记录规范词；只接受过滤器返回的已知词，不会被任意用户输入撑大。 */
    public void record(Collection<String> words) {
        if (words == null || words.isEmpty()) {
            return;
        }
        for (String word : words) {
            if (word != null && !word.isBlank()) {
                pending.computeIfAbsent(word, ignored -> new AtomicLong()).incrementAndGet();
            }
        }
    }

    @Override
    public void start() {
        if (!running.compareAndSet(false, true)) {
            return;
        }
        scheduler = Executors.newSingleThreadScheduledExecutor(
                Thread.ofPlatform().daemon(true).name("sensitive-hit-flusher").factory());
        scheduler.scheduleWithFixedDelay(this::flushSafely,
                FLUSH_INTERVAL_SECONDS, FLUSH_INTERVAL_SECONDS, TimeUnit.SECONDS);
    }

    synchronized void flush() {
        Map<String, Long> batch = new HashMap<>();
        pending.forEach((word, counter) -> {
            long count = counter.getAndSet(0L);
            if (count > 0L) {
                batch.put(word, count);
            }
        });
        if (batch.isEmpty()) {
            return;
        }
        try {
            redisTemplate.executePipelined((RedisCallback<Object>) connection -> {
                batch.forEach((word, count) -> connection.hashCommands().hIncrBy(
                        HIT_COUNT_KEY_BYTES, word.getBytes(StandardCharsets.UTF_8), count));
                return null;
            });
        } catch (RuntimeException failure) {
            // Redis 抖动时把本批计数合回内存，下一周期重试。
            batch.forEach((word, count) -> pending.computeIfAbsent(word, ignored -> new AtomicLong())
                    .addAndGet(count));
            throw failure;
        }
    }

    private void flushSafely() {
        try {
            flush();
        } catch (RuntimeException failure) {
            log.warn("刷新敏感词命中统计失败，已保留内存计数等待重试: {}", failure.getMessage());
        }
    }

    @Override
    public void stop() {
        if (!running.compareAndSet(true, false)) {
            return;
        }
        ScheduledExecutorService current = scheduler;
        if (current != null) {
            current.shutdown();
        }
        flushSafely();
    }

    @Override
    public boolean isRunning() {
        return running.get();
    }

    @Override
    public int getPhase() {
        return Integer.MAX_VALUE - 100;
    }
}
