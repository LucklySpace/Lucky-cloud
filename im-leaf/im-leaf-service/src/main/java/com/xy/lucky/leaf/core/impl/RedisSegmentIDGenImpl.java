package com.xy.lucky.leaf.core.impl;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xy.lucky.core.model.IMetaId;
import com.xy.lucky.leaf.core.IDGen;
import com.xy.lucky.leaf.model.IdMetaInfo;
import com.xy.lucky.leaf.repository.IdMetaInfoRepository;
import com.xy.lucky.leaf.segment.LocalSegment;
import com.xy.lucky.leaf.segment.SegmentBuffer;
import com.xy.lucky.leaf.segment.SegmentSnapshot;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.ReactiveRedisTemplate;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.io.File;
import java.nio.file.Paths;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

/**
 * Redis 号段模式 ID 生成器：双缓冲 + 异步预加载 + 本地快照恢复。
 */
@Slf4j
@Component("redisSegmentIDGen")
public class RedisSegmentIDGenImpl implements IDGen {

    private static final String LOCK_PREFIX = "lock:idgen:calibrate:";
    private static final long PERSIST_INTERVAL_SECONDS = 5L;

    private final ConcurrentHashMap<String, SegmentBuffer> segmentCache = new ConcurrentHashMap<>();
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final ExecutorService loaderPool;
    private final ScheduledExecutorService scheduler;
    private final AtomicBoolean dirty = new AtomicBoolean(false);

    @Resource
    private ReactiveRedisTemplate<String, Object> reactiveRedisTemplate;

    @Resource
    private IdMetaInfoRepository idMetaInfoRepository;

    @Resource
    private RedissonClient redissonClient;

    @Value("${generate.step:1000}")
    private int defaultStep;

    @Value("${generate.initialId:0}")
    private long initialId;

    @Value("${generate.prefetchThreshold:0.2}")
    private double prefetchThreshold;

    @Value("${generate.lockWaitSeconds:5}")
    private long lockWaitSeconds;

    @Value("${generate.lockLeaseSeconds:60}")
    private long lockLeaseSeconds;

    @Value("${generate.snapshotEnabled:false}")
    private boolean snapshotEnabled;

    @Value("${generate.localFallbackEnabled:false}")
    private boolean localFallbackEnabled;

    @Value("${generate.snapshotFile:idgen-segments.json}")
    private String snapshotFile;

    public RedisSegmentIDGenImpl() {
        int cpu = Math.max(1, Runtime.getRuntime().availableProcessors());
        this.loaderPool = Executors.newFixedThreadPool(Math.min(16, cpu * 2), r -> {
            Thread thread = new Thread(r, "idgen-segment-loader");
            thread.setDaemon(true);
            return thread;
        });
        this.scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread thread = new Thread(r, "idgen-segment-persist");
            thread.setDaemon(true);
            return thread;
        });
    }

    @PostConstruct
    public void start() {
        if (snapshotEnabled) {
            loadCacheFromFile();
        }
        scheduler.scheduleAtFixedRate(
                this::persistCacheIfDirty,
                PERSIST_INTERVAL_SECONDS,
                PERSIST_INTERVAL_SECONDS,
                TimeUnit.SECONDS);

        loaderPool.submit(() -> {
            try {
                String pong = reactiveRedisTemplate.getConnectionFactory()
                        .getReactiveConnection()
                        .ping()
                        .block(Duration.ofSeconds(2));
                log.info("Redis segment generator connected: {}", pong);
            } catch (Exception ex) {
                log.warn("Redis ping failed during startup: {}", ex.getMessage());
            }
        });
    }

    @Override
    public Mono<IMetaId> get(String key) {
        return Mono.fromCallable(() -> getId(key))
                .subscribeOn(Schedulers.boundedElastic());
    }

    @Override
    public IMetaId getId(String key) {
        SegmentBuffer buffer = segmentCache.computeIfAbsent(key, this::createBuffer);
        long id = buffer.nextId();
        return IMetaId.builder().longId(id).build();
    }

    @PreDestroy
    public void shutdown() {
        persistCacheIfDirty();
        loaderPool.shutdownNow();
        scheduler.shutdownNow();
    }

    private SegmentBuffer createBuffer(String key) {
        return SegmentBuffer.create(
                key,
                this::loadSegmentBlocking,
                loaderPool,
                prefetchThreshold,
                localFallbackEnabled ? exhaustedFallbackSegment() : null,
                () -> dirty.set(true));
    }

    private LocalSegment exhaustedFallbackSegment() {
        int step = Math.max(1, defaultStep);
        return new LocalSegment(initialId, initialId, step, initialId + 1L);
    }

    private void loadCacheFromFile() {
        File file = Paths.get(snapshotFile).toFile();
        if (!file.exists()) {
            return;
        }
        try {
            Map<String, SegmentSnapshot> snapshots = objectMapper.readValue(
                    file, new TypeReference<Map<String, SegmentSnapshot>>() {
                    });
            if (snapshots == null || snapshots.isEmpty()) {
                return;
            }
            snapshots.forEach((key, snapshot) -> segmentCache.put(
                    key,
                    SegmentBuffer.restore(key, snapshot, this::loadSegmentBlocking, loaderPool, prefetchThreshold, () -> dirty.set(true))));
            log.info("Restored {} segment snapshots from {}", snapshots.size(), snapshotFile);
        } catch (Exception ex) {
            log.warn("Failed to restore segment cache from {}: {}", snapshotFile, ex.getMessage());
        }
    }

    private void persistCacheIfDirty() {
        if (!dirty.getAndSet(false)) {
            return;
        }
        persistCacheToFile();
    }

    private synchronized void persistCacheToFile() {
        try {
            Map<String, SegmentSnapshot> snapshots = segmentCache.entrySet().stream()
                    .collect(Collectors.toMap(Map.Entry::getKey, entry -> entry.getValue().snapshot()));
            objectMapper.writeValue(new File(snapshotFile), snapshots);
            log.debug("Persisted {} segment snapshots", snapshots.size());
        } catch (Exception ex) {
            log.error("Persist segment cache failed", ex);
            dirty.set(true);
        }
    }

    private LocalSegment loadSegmentBlocking(String key) {
        String lockName = LOCK_PREFIX + key;
        RLock lock = redissonClient.getLock(lockName);
        boolean locked = false;
        try {
            locked = lock.tryLock(lockWaitSeconds, lockLeaseSeconds, TimeUnit.SECONDS);
            if (!locked) {
                throw new IllegalStateException("Failed to acquire distributed lock: " + lockName);
            }

            IdMetaInfo meta = idMetaInfoRepository.findById(key).orElseGet(() -> {
                IdMetaInfo created = IdMetaInfo.builder()
                        .id(key)
                        .maxId(initialId)
                        .step(defaultStep)
                        .updateTime(LocalDateTime.now())
                        .build();
                idMetaInfoRepository.save(created);
                log.info("[{}] initialized segment meta with step={}", key, defaultStep);
                return created;
            });

            int step = Math.max(1, meta.getStep() == null ? defaultStep : meta.getStep());

            Object redisValue = reactiveRedisTemplate.opsForValue().get(key).block(Duration.ofSeconds(2));
            if (redisValue == null) {
                reactiveRedisTemplate.opsForValue().set(key, meta.getMaxId()).block(Duration.ofSeconds(2));
            }

            Long newMax = reactiveRedisTemplate.opsForValue().increment(key, step).block(Duration.ofSeconds(3));
            if (newMax == null) {
                throw new IllegalStateException("Redis increment returned null for key=" + key);
            }

            long start = newMax - step + 1;
            long end = newMax;
            scheduleMetaPersist(meta, end);
            return new LocalSegment(start, end, step);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while acquiring lock: " + lockName, ex);
        } finally {
            if (locked && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    private void scheduleMetaPersist(IdMetaInfo meta, long end) {
        try {
            scheduler.submit(() -> {
                try {
                    meta.setMaxId(end);
                    meta.setUpdateTime(LocalDateTime.now());
                    idMetaInfoRepository.save(meta);
                } catch (Exception ex) {
                    log.error("[{}] persist segment meta failed", meta.getId(), ex);
                }
            });
        } catch (RejectedExecutionException ex) {
            log.warn("[{}] meta persist scheduling rejected", meta.getId());
        }
    }
}
