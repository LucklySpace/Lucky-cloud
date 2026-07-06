package com.xy.lucky.leaf.core.impl;

import com.xy.lucky.core.model.IMetaId;
import com.xy.lucky.leaf.config.NacosSnowflakeWorkerIdAllocator;
import com.xy.lucky.leaf.core.IDGen;
import com.xy.lucky.leaf.model.IdRingBuffer;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 基于 Snowflake 的 UID 生成器，带 RingBuffer 预填充。
 */
@Slf4j
@Component("uidIDGen")
public class UIDGenImpl implements IDGen {

    private final NacosSnowflakeWorkerIdAllocator workerIdAllocator;
    private final AtomicLong sequence = new AtomicLong(0L);
    private final AtomicBoolean fillInProgress = new AtomicBoolean(false);
    private final ExecutorService fillExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "uid-id-fill");
        thread.setDaemon(true);
        return thread;
    });

    @Value("${uid.epoch:1577836800000}")
    private long epoch;

    @Value("${uid.time-bits:41}")
    private int timeBits;

    @Value("${uid.worker-bits:10}")
    private int workerBits;

    @Value("${uid.sequence-bits:12}")
    private int sequenceBits;

    @Value("${uid.buffer-size-bits:10}")
    private int bufferSizeBits;

    @Value("${uid.padding-factor:0.2}")
    private double paddingFactor;

    private long maxWorkerId;
    private long maxSequence;
    private int timestampShift;
    private int workerShift;
    private long workerId = -1L;
    private volatile long lastTimestamp = -1L;

    private IdRingBuffer<Long> ringBuffer;
    private int bufferSize;

    public UIDGenImpl(NacosSnowflakeWorkerIdAllocator workerIdAllocator) {
        this.workerIdAllocator = workerIdAllocator;
    }

    @PostConstruct
    public void initialize() {
        this.maxWorkerId = ~(-1L << workerBits);
        this.maxSequence = ~(-1L << sequenceBits);
        this.workerShift = sequenceBits;
        this.timestampShift = sequenceBits + workerBits;
        this.bufferSize = 1 << bufferSizeBits;
        this.ringBuffer = new IdRingBuffer<>(bufferSize);

        long assignedWorkerId = workerIdAllocator.getWorkerId();
        if (assignedWorkerId < 0 || assignedWorkerId > maxWorkerId) {
            throw new IllegalArgumentException(
                    "workerId must be between 0 and " + maxWorkerId + ", got " + assignedWorkerId);
        }
        this.workerId = assignedWorkerId;
        fillBuffer();
        log.info("UID generator initialized: workerId={}, bufferSize={}", workerId, bufferSize);
    }

    @Override
    public Mono<IMetaId> get(String key) {
        return Mono.fromCallable(() -> getId(key));
    }

    @Override
    public IMetaId getId(String key) {
        ensureBufferCapacity();
        Long nextId = ringBuffer.take();
        return IMetaId.builder().longId(nextId).build();
    }

    @PreDestroy
    public void shutdown() {
        fillExecutor.shutdownNow();
    }

    private void ensureBufferCapacity() {
        if (ringBuffer.isEmpty()) {
            fillBuffer();
            return;
        }
        if (ringBuffer.size() >= bufferSize * paddingFactor) {
            return;
        }
        triggerAsyncFill();
    }

    private void triggerAsyncFill() {
        if (!fillInProgress.compareAndSet(false, true)) {
            return;
        }
        fillExecutor.submit(() -> {
            try {
                fillBuffer();
            } finally {
                fillInProgress.set(false);
            }
        });
    }

    private synchronized void fillBuffer() {
        while (!ringBuffer.isFull()) {
            ringBuffer.put(nextId());
        }
    }

    private synchronized long nextId() {
        long timestamp = Instant.now().toEpochMilli();
        if (timestamp < lastTimestamp) {
            throw new IllegalStateException(
                    "Clock moved backwards by " + (lastTimestamp - timestamp) + " ms");
        }

        if (timestamp == lastTimestamp) {
            long nextSequence = sequence.incrementAndGet() & maxSequence;
            if (nextSequence == 0) {
                timestamp = waitNextMillis(lastTimestamp);
            }
        } else {
            sequence.set(0L);
        }

        lastTimestamp = timestamp;
        return ((timestamp - epoch) << timestampShift)
                | (workerId << workerShift)
                | sequence.get();
    }

    private long waitNextMillis(long lastTs) {
        long timestamp;
        do {
            timestamp = Instant.now().toEpochMilli();
        } while (timestamp <= lastTs);
        return timestamp;
    }
}
