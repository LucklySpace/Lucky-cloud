package com.xy.lucky.leaf.core.impl;

import com.xy.lucky.core.model.IMetaId;
import com.xy.lucky.leaf.config.NacosSnowflakeWorkerIdAllocator;
import com.xy.lucky.leaf.core.IDGen;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * 高性能无锁 Snowflake ID 生成器。
 */
@Slf4j
@Component("snowflakeIDGen")
public class SnowflakeIDGenImpl implements IDGen {

    private static final long EPOCH = 1622505600000L;
    private static final long WORKER_ID_BITS = 10L;
    private static final long SEQUENCE_BITS = 12L;
    private static final long MAX_WORKER_ID = ~(-1L << WORKER_ID_BITS);
    private static final long SEQUENCE_MASK = ~(-1L << SEQUENCE_BITS);
    private static final long WORKER_ID_SHIFT = SEQUENCE_BITS;
    private static final long TIMESTAMP_LEFT_SHIFT = SEQUENCE_BITS + WORKER_ID_BITS;
    private static final long MAX_CLOCK_BACK_MS = 5000L;

    private final SnowflakeIdWorker worker;

    public SnowflakeIDGenImpl(NacosSnowflakeWorkerIdAllocator workerIdAllocator) {
        long workerId = workerIdAllocator.getWorkerId();
        if (workerId < 0 || workerId > MAX_WORKER_ID) {
            throw new IllegalArgumentException("Invalid workerId: " + workerId);
        }
        this.worker = new SnowflakeIdWorker(workerId);
    }

    @Override
    public Mono<IMetaId> get(String key) {
        return Mono.fromCallable(() -> getId(key));
    }

    @Override
    public IMetaId getId(String key) {
        return IMetaId.builder().longId(worker.nextId()).build();
    }

    /**
     * Snowflake 核心算法，独立封装便于单测。
     */
    static final class SnowflakeIdWorker {

        private final long workerId;
        private final java.util.concurrent.atomic.AtomicLong state = new java.util.concurrent.atomic.AtomicLong(0L);

        SnowflakeIdWorker(long workerId) {
            this.workerId = workerId;
        }

        long nextId() {
            while (true) {
                long currentState = state.get();
                long lastTimestamp = currentState >>> SEQUENCE_BITS;
                long sequence = currentState & SEQUENCE_MASK;

                long now = System.currentTimeMillis();
                if (now < lastTimestamp) {
                    long offset = lastTimestamp - now;
                    if (offset > MAX_CLOCK_BACK_MS) {
                        log.warn("时钟回滚超过容忍阈值 {}ms (实际 {}ms)，使用 lastTimestamp 续用", MAX_CLOCK_BACK_MS, offset);
                        // 大范围回滚：使用上一周期的 timestamp + sequence，继续递进
                        // 因 sequence 已耗尽时会自然等待，不会产生重复 ID
                        now = lastTimestamp;
                    } else {
                        now = waitUntil(now, lastTimestamp);
                    }
                    continue;
                }

                long nextSequence;
                long nextTimestamp = now;
                if (now == lastTimestamp) {
                    nextSequence = sequence + 1;
                    if (nextSequence > SEQUENCE_MASK) {
                        nextTimestamp = waitUntil(now, now + 1);
                        nextSequence = 0;
                    }
                } else {
                    nextSequence = 0;
                }

                long nextState = (nextTimestamp << SEQUENCE_BITS) | nextSequence;
                if (state.compareAndSet(currentState, nextState)) {
                    return composeId(nextTimestamp, nextSequence);
                }
            }
        }

        private long waitUntil(long currentTimestamp, long targetTimestamp) {
            long timestamp = currentTimestamp;
            int spins = 0;
            while (timestamp < targetTimestamp) {
                spins++;
                Thread.onSpinWait();
                if ((spins & 0xF) == 0) {
                    java.util.concurrent.locks.LockSupport.parkNanos(1000L);
                }
                timestamp = System.currentTimeMillis();
            }
            return timestamp;
        }

        private long composeId(long timestampMs, long sequence) {
            return ((timestampMs - EPOCH) << TIMESTAMP_LEFT_SHIFT)
                    | (workerId << WORKER_ID_SHIFT)
                    | sequence;
        }
    }
}
