package com.xy.lucky.message.sensitive;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.SmartLifecycle;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 消息热路径只做内存记账，后台合并后通过 Redis pipeline 批量落库：
 * <ul>
 *   <li>聚合计数（{@link #HIT_COUNT_KEY} Hash，词→次数）——回答「哪些词最常触发」；</li>
 *   <li>逐条审计（{@link #AUDIT_KEY} List，LPUSH+LTRIM 封顶）——回答「某条命中的来龙去脉」，供合规/取证。</li>
 * </ul>
 * 两者均为尽力而为：热路径非阻塞、失败不影响过滤与消息主流程。
 */
@Slf4j
@Component
public class SensitiveWordHitRecorder implements SmartLifecycle {

    public static final String HIT_COUNT_KEY = "im:sensitive:hits";
    /** 命中审计留痕列表键（最近 N 条，LPUSH 新在前）。 */
    public static final String AUDIT_KEY = "im:sensitive:audit";
    private static final long FLUSH_INTERVAL_SECONDS = 5L;
    private static final byte[] HIT_COUNT_KEY_BYTES = HIT_COUNT_KEY.getBytes(StandardCharsets.UTF_8);
    private static final byte[] AUDIT_KEY_BYTES = AUDIT_KEY.getBytes(StandardCharsets.UTF_8);
    /** Redis 审计列表封顶条数：环形保留最近这么多条，防无界增长。 */
    private static final long AUDIT_MAX_ENTRIES = 1000L;
    /** 内存审计缓冲容量：满则丢弃新审计（尽力而为，绝不阻塞热路径）。 */
    private static final int AUDIT_BUFFER_CAPACITY = 2000;
    /** 单次刷入最多写多少条审计，避免一次 pipeline 过大。 */
    private static final int AUDIT_DRAIN_MAX = 500;

    private final StringRedisTemplate redisTemplate;
    private final ConcurrentHashMap<String, AtomicLong> pending = new ConcurrentHashMap<>();
    private final BlockingQueue<String> pendingAudits = new ArrayBlockingQueue<>(AUDIT_BUFFER_CAPACITY);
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

    /** 非阻塞记录一条命中审计（已序列化 JSON）；缓冲满则丢弃，绝不阻塞消息热路径。 */
    public void recordAudit(String auditJson) {
        if (auditJson != null && !auditJson.isBlank()) {
            pendingAudits.offer(auditJson);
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
        try {
            flushCounts();
        } finally {
            // 审计独立于计数：即便计数刷入失败也尽力落审计（审计自身失败只丢弃、不外抛）。
            flushAudits();
        }
    }

    private void flushCounts() {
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

    /** 逐条审计批量落 Redis List：LPUSH 新在前 + LTRIM 环形封顶；失败即丢弃本批（不回灌，防无界堆积）。 */
    private void flushAudits() {
        if (pendingAudits.isEmpty()) {
            return;
        }
        List<String> drained = new ArrayList<>(Math.min(AUDIT_DRAIN_MAX, pendingAudits.size()));
        pendingAudits.drainTo(drained, AUDIT_DRAIN_MAX);
        if (drained.isEmpty()) {
            return;
        }
        try {
            redisTemplate.executePipelined((RedisCallback<Object>) connection -> {
                for (String audit : drained) {
                    connection.listCommands().lPush(AUDIT_KEY_BYTES, audit.getBytes(StandardCharsets.UTF_8));
                }
                connection.listCommands().lTrim(AUDIT_KEY_BYTES, 0, AUDIT_MAX_ENTRIES - 1);
                return null;
            });
        } catch (RuntimeException failure) {
            log.warn("刷新敏感词命中审计失败(丢弃本批 {} 条): {}", drained.size(), failure.getMessage());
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
