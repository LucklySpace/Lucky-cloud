package com.xy.lucky.leaf.segment;

import com.xy.lucky.general.exception.GlobalException;
import com.xy.lucky.general.response.domain.ResultCode;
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
    private final Runnable changeListener;

    private final AtomicBoolean loading = new AtomicBoolean(false);
    private volatile LocalSegment current;
    private volatile LocalSegment nextSegment;

    public SegmentBuffer(String key,
                         SegmentLoader loader,
                         ExecutorService loaderPool,
                         double prefetchThreshold,
                         LocalSegment fallbackSegment,
                         Runnable changeListener) {
        this.key = key;
        this.loader = loader;
        this.loaderPool = loaderPool;
        this.prefetchThreshold = prefetchThreshold;
        this.fallbackSegment = fallbackSegment;
        this.changeListener = changeListener == null ? () -> {
        } : changeListener;
    }

    public static SegmentBuffer create(String key,
                                       SegmentLoader loader,
                                       ExecutorService loaderPool,
                                       double prefetchThreshold,
                                       LocalSegment fallbackSegment,
                                       Runnable changeListener) {
        SegmentBuffer buffer = new SegmentBuffer(key, loader, loaderPool, prefetchThreshold, fallbackSegment, changeListener);
        buffer.initialize();
        return buffer;
    }

    public static SegmentBuffer restore(String key,
                                        SegmentSnapshot snapshot,
                                        SegmentLoader loader,
                                        ExecutorService loaderPool,
                                        double prefetchThreshold,
                                        Runnable changeListener) {
        SegmentBuffer buffer = new SegmentBuffer(key, loader, loaderPool, prefetchThreshold, null, changeListener);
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
                        changeListener.run();
                        continue;
                    }
                }
                continue;
            }

            triggerAsyncLoad();
            retry++;
            if (retry > 200) {
                throw new GlobalException(ResultCode.LEAF_SEGMENT_EXHAUSTED, "号段耗尽且预取未就绪, key=" + key);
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
            changeListener.run();
        } catch (Exception ex) {
            if (fallbackSegment == null) {
                throw new IllegalStateException("Initial segment load failed for key=" + key, ex);
            }
            log.warn("[{}] initial segment load failed, using explicit fallback segment", key, ex);
            current = fallbackSegment;
            changeListener.run();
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
                        changeListener.run();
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
