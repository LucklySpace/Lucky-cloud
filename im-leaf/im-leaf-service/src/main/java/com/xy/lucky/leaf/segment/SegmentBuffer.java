package com.xy.lucky.leaf.segment;

import lombok.extern.slf4j.Slf4j;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.LockSupport;

/**
 * 双缓冲号段：当前段 + 预加载段，支持异步 prefetch。
 */
@Slf4j
public final class SegmentBuffer {

    private final String key;
    private final SegmentLoader loader;
    private final ExecutorService loaderPool;
    private final double prefetchThreshold;
    private final LocalSegment fallbackSegment;

    private final AtomicBoolean loading = new AtomicBoolean(false);
    private volatile LocalSegment current;
    private volatile LocalSegment nextSegment;

    public SegmentBuffer(String key,
                         SegmentLoader loader,
                         ExecutorService loaderPool,
                         double prefetchThreshold,
                         LocalSegment fallbackSegment) {
        this.key = key;
        this.loader = loader;
        this.loaderPool = loaderPool;
        this.prefetchThreshold = prefetchThreshold;
        this.fallbackSegment = fallbackSegment;
    }

    public static SegmentBuffer create(String key,
                                       SegmentLoader loader,
                                       ExecutorService loaderPool,
                                       double prefetchThreshold,
                                       LocalSegment fallbackSegment) {
        SegmentBuffer buffer = new SegmentBuffer(key, loader, loaderPool, prefetchThreshold, fallbackSegment);
        buffer.initialize();
        return buffer;
    }

    public static SegmentBuffer restore(String key,
                                        SegmentSnapshot snapshot,
                                        SegmentLoader loader,
                                        ExecutorService loaderPool,
                                        double prefetchThreshold) {
        SegmentBuffer buffer = new SegmentBuffer(key, loader, loaderPool, prefetchThreshold, null);
        buffer.current = new LocalSegment(
                snapshot.getCurrentStart(),
                snapshot.getCurrentEnd(),
                snapshot.getCurrentStep(),
                snapshot.getCurrentCursor());
        if (snapshot.getNextStart() != null && snapshot.getNextEnd() != null && snapshot.getNextStep() != null) {
            buffer.nextSegment = new LocalSegment(
                    snapshot.getNextStart(),
                    snapshot.getNextEnd(),
                    snapshot.getNextStep());
        }
        return buffer;
    }

    public long nextId() {
        int retry = 0;
        while (true) {
            LocalSegment segment = current;
            long id = segment.next();

            if (id != LocalSegment.EXHAUSTED) {
                if (segment.remaining() < segment.getStep() * prefetchThreshold) {
                    triggerAsyncLoad();
                }
                return id;
            }

            LocalSegment prefetched = nextSegment;
            if (prefetched != null) {
                synchronized (this) {
                    if (current == segment && nextSegment != null) {
                        current = nextSegment;
                        nextSegment = null;
                        continue;
                    }
                }
                continue;
            }

            triggerAsyncLoad();
            retry++;
            if (retry > 200) {
                throw new IllegalStateException("Segment exhausted and prefetch not ready for key=" + key);
            }
            LockSupport.parkNanos(Math.min(1_000L * retry, 1_000_000L));
        }
    }

    public SegmentSnapshot snapshot() {
        SegmentSnapshot snap = new SegmentSnapshot();
        LocalSegment cur = current;
        snap.setCurrentStart(cur.getStart());
        snap.setCurrentEnd(cur.getEnd());
        snap.setCurrentCursor(cur.getCursor());
        snap.setCurrentStep(cur.getStep());

        LocalSegment next = nextSegment;
        if (next != null) {
            snap.setNextStart(next.getStart());
            snap.setNextEnd(next.getEnd());
            snap.setNextStep(next.getStep());
        }
        return snap;
    }

    private void initialize() {
        Future<LocalSegment> future = loaderPool.submit(() -> loader.load(key));
        try {
            current = future.get(3, TimeUnit.SECONDS);
        } catch (Exception ex) {
            log.warn("[{}] initial segment load failed, using fallback segment", key, ex);
            current = fallbackSegment;
            triggerAsyncLoad();
        }
    }

    private void triggerAsyncLoad() {
        if (nextSegment != null || !loading.compareAndSet(false, true)) {
            return;
        }
        loaderPool.submit(() -> {
            try {
                LocalSegment loaded = loader.load(key);
                synchronized (this) {
                    if (nextSegment == null) {
                        nextSegment = loaded;
                    } else {
                        log.debug("[{}] next segment already present, discarding {}-{}",
                                key, loaded.getStart(), loaded.getEnd());
                    }
                }
            } catch (Exception ex) {
                log.error("[{}] async segment load failed", key, ex);
            } finally {
                loading.set(false);
            }
        });
    }
}
