package com.xy.lucky.leaf.segment;

import lombok.Getter;

import java.util.concurrent.atomic.AtomicLong;

/**
 * 本地号段：线程安全、无锁递增。
 */
public final class LocalSegment {

    public static final long EXHAUSTED = Long.MIN_VALUE;

    @Getter
    private final long start;
    @Getter
    private final long end;
    @Getter
    private final int step;

    private final AtomicLong cursor;

    public LocalSegment(long start, long end, int step) {
        this(start, end, step, start);
    }

    public LocalSegment(long start, long end, int step, long currentCursor) {
        if (step < 1) {
            throw new IllegalArgumentException("step must be >= 1");
        }
        if (start > end) {
            throw new IllegalArgumentException("start must be <= end");
        }
        this.start = start;
        this.end = end;
        this.step = step;
        this.cursor = new AtomicLong(Math.max(currentCursor, start));
    }

    /**
     * @return 下一个 ID；号段耗尽时返回 {@link #EXHAUSTED}
     */
    public long next() {
        while (true) {
            long current = cursor.get();
            if (current > end) {
                return EXHAUSTED;
            }
            if (cursor.compareAndSet(current, current + 1)) {
                return current;
            }
        }
    }

    public long remaining() {
        long current = cursor.get();
        return Math.max(0, end - current + 1);
    }

    public long getCursor() {
        return cursor.get();
    }
}
