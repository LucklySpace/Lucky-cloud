package com.xy.lucky.leaf.core.impl;

import com.xy.lucky.core.model.IMetaId;
import com.xy.lucky.leaf.core.IDGen;
import com.xy.lucky.leaf.model.IdRingBuffer;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * UUID 生成器，使用有界队列预生成 ID 以降低分配开销。
 */
@Component("uuidIDGen")
public class UuidGenImpl implements IDGen {

    private final ExecutorService fillExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "uuid-id-fill");
        thread.setDaemon(true);
        return thread;
    });
    private final AtomicBoolean fillInProgress = new AtomicBoolean(false);

    @Value("${uuid.buffer-size-bits:10}")
    private int bufferSizeBits;

    @Value("${uuid.padding-factor:0.2}")
    private double paddingFactor;

    private IdRingBuffer<String> ringBuffer;
    private int bufferSize;

    @PostConstruct
    public void initialize() {
        this.bufferSize = 1 << bufferSizeBits;
        this.ringBuffer = new IdRingBuffer<>(bufferSize);
        fillBuffer();
    }

    @Override
    public Mono<IMetaId> get(String key) {
        return Mono.fromCallable(() -> getId(key));
    }

    @Override
    public IMetaId getId(String key) {
        ensureBufferCapacity();
        return IMetaId.builder().stringId(ringBuffer.take()).build();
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

    private void fillBuffer() {
        while (!ringBuffer.isFull()) {
            ringBuffer.put(UUID.randomUUID().toString());
        }
    }
}
