package com.xy.lucky.message.sequence;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 段式序号分配器测试。用一个「每会话原子 INCRBY 计数器」模拟 Redis 权威计数器，
 * 从而脱离 Redis 验证单调、块摊薄、跨实例互斥（rebalance 安全）、冷启动 baseline、并发安全。
 */
class SessionSequenceAllocatorTest {

    /** 模拟 Redis：每会话一个计数器（起点=baseline），每次预留 INCRBY step，返回块上界（含）。 */
    static final class FakeCounter implements SessionSequenceAllocator.BlockReserver {
        final Map<Long, AtomicLong> counters = new ConcurrentHashMap<>();
        final Map<Long, Long> baselines;
        final AtomicInteger reserveCalls = new AtomicInteger();

        FakeCounter() {
            this(new HashMap<>());
        }

        FakeCounter(Map<Long, Long> baselines) {
            this.baselines = baselines;
        }

        @Override
        public long reserveTop(long sessionId, boolean groupSession, int step) {
            reserveCalls.incrementAndGet();
            return counters
                    .computeIfAbsent(sessionId, k -> new AtomicLong(baselines.getOrDefault(k, 0L)))
                    .addAndGet(step);
        }
    }

    @Test
    void monotonicContiguousFromColdStart() {
        SessionSequenceAllocator alloc = new SessionSequenceAllocator(new FakeCounter(), 10, 1000);
        for (long expected = 1; expected <= 25; expected++) {
            assertThat(alloc.next(42L, false)).isEqualTo(expected);
        }
    }

    @Test
    void amortizesRedisRoundTrips() {
        FakeCounter counter = new FakeCounter();
        SessionSequenceAllocator alloc = new SessionSequenceAllocator(counter, 10, 1000);
        for (int i = 0; i < 25; i++) {
            alloc.next(42L, false);
        }
        // 25 条消息、块长 10 → 只需 3 次预留（ceil(25/10)）
        assertThat(counter.reserveCalls.get()).isEqualTo(3);
    }

    @Test
    void blockSizeOneEqualsPerMessageIncr() {
        FakeCounter counter = new FakeCounter();
        SessionSequenceAllocator alloc = new SessionSequenceAllocator(counter, 1, 1000);
        for (long expected = 1; expected <= 5; expected++) {
            assertThat(alloc.next(7L, true)).isEqualTo(expected);
        }
        // block-size=1：每条一次预留，与逐条 INCR 语义一致
        assertThat(counter.reserveCalls.get()).isEqualTo(5);
    }

    @Test
    void coldStartHonorsPersistedBaseline() {
        // 会话历史最大序号=100，冷启动后应从 101 继续
        Map<Long, Long> baselines = new HashMap<>();
        baselines.put(9L, 100L);
        SessionSequenceAllocator alloc = new SessionSequenceAllocator(new FakeCounter(baselines), 10, 1000);
        assertThat(alloc.next(9L, false)).isEqualTo(101L);
        assertThat(alloc.next(9L, false)).isEqualTo(102L);
    }

    @Test
    void sessionsAreIndependent() {
        SessionSequenceAllocator alloc = new SessionSequenceAllocator(new FakeCounter(), 5, 1000);
        assertThat(alloc.next(1L, false)).isEqualTo(1L);
        assertThat(alloc.next(2L, false)).isEqualTo(1L);
        assertThat(alloc.next(1L, false)).isEqualTo(2L);
        assertThat(alloc.next(2L, true)).isEqualTo(2L);
    }

    @Test
    void twoInstancesNeverReuseSequence_rebalanceSafety() {
        // 两个分配器共享同一权威计数器（模拟同一会话被两实例先后/瞬时同时持有）
        FakeCounter shared = new FakeCounter();
        SessionSequenceAllocator a = new SessionSequenceAllocator(shared, 8, 1000);
        SessionSequenceAllocator b = new SessionSequenceAllocator(shared, 8, 1000);
        Set<Long> seen = new java.util.HashSet<>();
        // 交替取号，模拟切换/双主窗口
        for (int i = 0; i < 100; i++) {
            SessionSequenceAllocator who = (i % 3 == 0) ? b : a;
            long seq = who.next(55L, false);
            assertThat(seen.add(seq)).as("序号 %s 被重复发放", seq).isTrue();
        }
    }

    /**
     * 归属「被收走 → 他人发号 → 回到本实例」后，本实例不得复用旧段发出更小的序号。
     *
     * <p>这是段式发号最危险的失效模式：块内还有余量的存活实例（未重启，缓存尚在）重新获得归属时，
     * 若不作废旧段就会发出比接管方已发出的<b>更小</b>的序号。序号是会话内唯一的顺序真相，
     * 倒退即永久乱序且客户端补拉不回。作废由 {@code UpstreamPartitionCoordinator.release} 兑现。</p>
     */
    @Test
    void regainedOwnershipMustNotEmitLowerSequence() {
        FakeCounter shared = new FakeCounter();
        SessionSequenceAllocator a = new SessionSequenceAllocator(shared, 256, 1000);
        SessionSequenceAllocator b = new SessionSequenceAllocator(shared, 256, 1000);
        long session = 55L;

        // A 持有归属，块 [1..256] 只用掉 4 个，段内尚有余量
        long lastFromA = 0L;
        for (int i = 0; i < 4; i++) {
            lastFromA = a.next(session, false);
        }

        // 归属被收走：A 必须作废缓存段（release 的语义），否则旧段幸存
        a.evictAll();

        // B 接管并发号，权威计数器推进到更高的块
        long lastFromB = 0L;
        for (int i = 0; i < 3; i++) {
            lastFromB = b.next(session, false);
        }
        assertThat(lastFromB).isGreaterThan(lastFromA);

        // 归属回到 A（进程未重启，缓存仍在）——此后发出的号必须严格高于 B 已发出的
        long afterRegain = a.next(session, false);
        assertThat(afterRegain)
                .as("归属回来后复用了旧段，序号从 %s 倒退到 %s", lastFromB, afterRegain)
                .isGreaterThan(lastFromB);
    }

    /** 作废是幂等的：重复作废 / 空缓存作废都不应影响后续发号的单调性。 */
    @Test
    void evictAllIsIdempotent() {
        SessionSequenceAllocator alloc = new SessionSequenceAllocator(new FakeCounter(), 8, 1000);
        alloc.evictAll();
        long first = alloc.next(3L, false);
        alloc.evictAll();
        alloc.evictAll();
        assertThat(alloc.next(3L, false)).isGreaterThan(first);
    }

    @Test
    void evictionKeepsMonotonicPerSession() {
        // 极小缓存 + 大量会话制造淘汰；被淘汰会话再访问必须仍严格递增（新块在更高处）
        SessionSequenceAllocator alloc = new SessionSequenceAllocator(new FakeCounter(), 4, 16);
        long firstOfHot = alloc.next(0L, false);
        for (long s = 1; s <= 200; s++) {
            alloc.next(s, false); // 冲刷缓存，把会话 0 挤出
        }
        long secondOfHot = alloc.next(0L, false);
        assertThat(secondOfHot).isGreaterThan(firstOfHot);
    }

    @Test
    void concurrentNextIsUniqueAndComplete() throws Exception {
        FakeCounter counter = new FakeCounter();
        SessionSequenceAllocator alloc = new SessionSequenceAllocator(counter, 16, 1000);
        int threads = 8;
        int perThread = 5000;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        Set<Long> seen = ConcurrentHashMap.newKeySet();
        AtomicInteger dups = new AtomicInteger();
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);
        for (int t = 0; t < threads; t++) {
            pool.submit(() -> {
                try {
                    start.await();
                    for (int i = 0; i < perThread; i++) {
                        if (!seen.add(alloc.next(123L, false))) {
                            dups.incrementAndGet();
                        }
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    done.countDown();
                }
            });
        }
        start.countDown();
        assertThat(done.await(30, TimeUnit.SECONDS)).isTrue();
        pool.shutdownNow();
        int total = threads * perThread;
        assertThat(dups.get()).as("并发发号出现重复").isZero();
        assertThat(seen).hasSize(total);
        // 无空洞（单实例连续预留）：最大值恰为总数
        assertThat(seen).contains((long) total);
    }

    @Test
    void reserveFailureThrows() {
        SessionSequenceAllocator alloc = new SessionSequenceAllocator(
                (sessionId, group, step) -> -1L, 10, 1000);
        assertThatThrownBy(() -> alloc.next(1L, false))
                .isInstanceOf(IllegalStateException.class);
    }
}
