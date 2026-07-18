package com.xy.lucky.leaf.core.impl;

import com.xy.lucky.core.model.IMetaId;
import com.xy.lucky.general.exception.GlobalException;
import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.leaf.config.NacosSnowflakeWorkerIdAllocator;
import com.xy.lucky.leaf.core.IDGen;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * 高性能无锁 Snowflake ID 生成器。
 * <p>
 * 发号器不再永久绑定启动时快照的 workerId：改为每次发号经 {@link #currentWorker()} 向
 * {@link NacosSnowflakeWorkerIdAllocator} 校验当前 workerId。租约丢失时 allocator 会将
 * workerId 置回 -1（fence），此处及 {@link SnowflakeIdWorker#nextId()} 内的闸门都会 fail-fast，
 * 避免在已易主的 workerId 上继续发号造成跨实例撞号；重分配到新号后自动切换 worker 实例。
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

    private final NacosSnowflakeWorkerIdAllocator workerIdAllocator;
    /** 绑定当前 workerId 的发号器实例；workerId 变更（fence 后重分配为新号）时整体替换。 */
    private volatile SnowflakeIdWorker worker;

    public SnowflakeIDGenImpl(NacosSnowflakeWorkerIdAllocator workerIdAllocator) {
        this.workerIdAllocator = workerIdAllocator;
        long workerId = workerIdAllocator.getWorkerId();
        if (workerId < 0 || workerId > MAX_WORKER_ID) {
            throw new IllegalArgumentException("Invalid workerId: " + workerId);
        }
        rebind(workerId);
    }

    @Override
    public Mono<IMetaId> get(String key) {
        return Mono.fromCallable(() -> getId(key));
    }

    @Override
    public IMetaId getId(String key) {
        return IMetaId.builder().longId(currentWorker().nextId()).build();
    }

    /**
     * 取当前可用发号器：workerId 被 fence（-1）时 fail-fast；被重分配为新号时切换 worker 实例。
     */
    private SnowflakeIdWorker currentWorker() {
        long workerId = workerIdAllocator.getWorkerId();
        if (workerId < 0) {
            throw new GlobalException(ResultCode.LEAF_WORKER_ID_FENCED,
                    "Snowflake workerId 租约丢失，发号已熔断，请稍后重试");
        }
        SnowflakeIdWorker current = worker;
        if (current != null && current.workerId() == workerId) {
            return current;
        }
        return rebind(workerId);
    }

    private synchronized SnowflakeIdWorker rebind(long workerId) {
        SnowflakeIdWorker current = worker;
        if (current == null || current.workerId() != workerId) {
            // 闸门绑定这一具体 workerId：owner 变更或租约过期时 isIssuable 立即转 false
            worker = new SnowflakeIdWorker(
                    workerId,
                    System::currentTimeMillis,
                    now -> workerIdAllocator.isIssuable(workerId, now));
            log.warn("Snowflake worker (re)bound to workerId={}", workerId);
        }
        return worker;
    }

    /**
     * Snowflake 核心算法，独立封装便于单测。
     */
    static final class SnowflakeIdWorker {

        private final long workerId;
        private final java.util.function.LongSupplier clock;
        /** 发号闸门：入参为当前时间戳；返回 false 表示租约已失，nextId 立即 fail-fast。 */
        private final java.util.function.LongPredicate issuableAt;
        private final java.util.concurrent.atomic.AtomicLong state = new java.util.concurrent.atomic.AtomicLong(0L);
        /** 大幅回拨告警节流：回拨期间每毫秒可发数千号，绝不能每号一条 warn（会刷屏）。 */
        private final java.util.concurrent.atomic.AtomicLong lastClockBackWarnAt = new java.util.concurrent.atomic.AtomicLong(0L);

        SnowflakeIdWorker(long workerId) {
            this(workerId, System::currentTimeMillis);
        }

        /** 注入时钟便于单测时钟回拨（生产走 System::currentTimeMillis）；闸门默认恒放行。 */
        SnowflakeIdWorker(long workerId, java.util.function.LongSupplier clock) {
            this(workerId, clock, ts -> true);
        }

        /** 完整构造：注入时钟与发号闸门（生产由 allocator 提供 fence 判据）。 */
        SnowflakeIdWorker(long workerId, java.util.function.LongSupplier clock,
                          java.util.function.LongPredicate issuableAt) {
            this.workerId = workerId;
            this.clock = clock;
            this.issuableAt = issuableAt;
        }

        long workerId() {
            return workerId;
        }

        long nextId() {
            while (true) {
                long currentState = state.get();
                long lastTimestamp = currentState >>> SEQUENCE_BITS;
                long sequence = currentState & SEQUENCE_MASK;

                long now = clock.getAsLong();
                // 闸门在真实时钟读数上逐次校验：租约丢失/过期/被重分配即 fail-fast，绝不在已易主的 workerId 上发号
                if (!issuableAt.test(now)) {
                    throw new GlobalException(ResultCode.LEAF_WORKER_ID_FENCED,
                            "Snowflake workerId 租约丢失，发号已熔断，请稍后重试");
                }
                if (now < lastTimestamp) {
                    long offset = lastTimestamp - now;
                    if (offset <= MAX_CLOCK_BACK_MS) {
                        // 小幅回拨：短暂等待时钟追平后重试，避免与已发号时间戳重叠
                        waitUntil(now, lastTimestamp);
                        continue;
                    }
                    // 大幅回拨：不长时间阻塞；在 lastTimestamp 上继续按 sequence 递进发号（单调、不重复）。
                    // 关键——此处绝不能 continue：continue 会回到顶部重读真实时钟(仍落后) → 死热循环 + 日志洪水；
                    // 必须带着 now=lastTimestamp 落入下方 now==lastTimestamp 分支。sequence 耗尽时会自然阻塞到下一毫秒。
                    warnClockBackThrottled(offset);
                    now = lastTimestamp;
                }

                long nextTimestamp = now;
                long nextSequence;
                if (now == lastTimestamp) {
                    nextSequence = (sequence + 1) & SEQUENCE_MASK;
                    if (nextSequence == 0) {
                        // 当前毫秒 4096 序列耗尽：等到下一毫秒（回拨场景会阻塞到真实时钟追上 lastTimestamp+1）
                        nextTimestamp = waitUntil(now, lastTimestamp + 1);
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

        private void warnClockBackThrottled(long offset) {
            long now = clock.getAsLong();
            long last = lastClockBackWarnAt.get();
            if (now - last >= 1000L && lastClockBackWarnAt.compareAndSet(last, now)) {
                log.warn("时钟回拨超过容忍阈值 {}ms(实际 {}ms)：在 lastTimestamp 上继续递进发号，保证单调不重复",
                        MAX_CLOCK_BACK_MS, offset);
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
                timestamp = clock.getAsLong();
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
