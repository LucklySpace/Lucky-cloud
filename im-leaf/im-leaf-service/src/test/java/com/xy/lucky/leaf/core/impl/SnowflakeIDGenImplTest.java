package com.xy.lucky.leaf.core.impl;

import com.xy.lucky.general.exception.GlobalException;
import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.leaf.config.NacosSnowflakeWorkerIdAllocator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Snowflake 核心算法单测——重点覆盖时钟回拨（用注入时钟，确定性、无并发抖动）
 * 以及租约丢失后的发号熔断（fence）。
 */
class SnowflakeIDGenImplTest {

    private static final long BASE = 1_700_000_000_000L;
    private static final long WORKER_ID_MASK = 0x3FFL; // 10 位 workerId

    @Test
    void issuesMonotonicUniqueIdsWithinSameMillis() {
        AtomicLong clock = new AtomicLong(BASE);
        SnowflakeIDGenImpl.SnowflakeIdWorker worker =
                new SnowflakeIDGenImpl.SnowflakeIdWorker(1L, clock::get);

        long prev = Long.MIN_VALUE;
        Set<Long> ids = new HashSet<>();
        for (int i = 0; i < 1000; i++) {   // 同毫秒内(<4096) sequence 递增，不触发等待
            long id = worker.nextId();
            assertTrue(id > prev, "ID 必须单调递增");
            assertTrue(ids.add(id), "ID 必须唯一");
            prev = id;
        }
    }

    /**
     * 大幅时钟回拨（>5s 容忍阈值）：应在 lastTimestamp 上继续递进发号，单调不重复、且不挂起。
     * <p>旧实现此处 `now=lastTimestamp` 后紧跟 continue，回到顶部重读仍落后的真实时钟 → 死热循环，
     * 本用例会因 {@code @Timeout} 超时而失败——即回归防线。
     */
    @Test
    @Timeout(value = 5, unit = TimeUnit.SECONDS)
    void largeClockRollbackKeepsIssuingWithoutHangOrDuplicates() {
        AtomicLong clock = new AtomicLong(BASE);
        SnowflakeIDGenImpl.SnowflakeIdWorker worker =
                new SnowflakeIDGenImpl.SnowflakeIdWorker(1L, clock::get);

        long prev = worker.nextId();
        Set<Long> ids = new HashSet<>();
        ids.add(prev);

        clock.addAndGet(-6_000L);          // 回拨 6s（> MAX_CLOCK_BACK_MS=5s）

        for (int i = 0; i < 500; i++) {    // 回拨期间继续发号（<4096 不触发跨毫秒等待）
            long id = worker.nextId();
            assertTrue(id > prev, "回拨期间 ID 仍须单调递增");
            assertTrue(ids.add(id), "回拨期间 ID 不得重复");
            prev = id;
        }
    }

    /** 闸门关闭（租约丢失）后 nextId 必须立即 fail-fast，抛 LEAF_WORKER_ID_FENCED，绝不继续发号。 */
    @Test
    void nextIdFailsFastWhenLeaseGateClosed() {
        AtomicLong clock = new AtomicLong(BASE);
        AtomicBoolean issuable = new AtomicBoolean(true);
        SnowflakeIDGenImpl.SnowflakeIdWorker worker =
                new SnowflakeIDGenImpl.SnowflakeIdWorker(1L, clock::get, ts -> issuable.get());

        assertTrue(worker.nextId() > 0, "闸门开启时应正常发号");

        issuable.set(false);              // 模拟 allocator 检测到租约丢失后 fence
        GlobalException ex = assertThrows(GlobalException.class, worker::nextId);
        assertEquals(ResultCode.LEAF_WORKER_ID_FENCED.getCode(), ex.getCode());
    }

    /** 发号器随 allocator 的 workerId 变化而重绑：fence(-1) 时 fail-fast，重分配为新号时切换 worker。 */
    @Test
    void getIdRebindsOnWorkerIdChangeAndFencesWhenNegative() {
        NacosSnowflakeWorkerIdAllocator allocator = mock(NacosSnowflakeWorkerIdAllocator.class);
        when(allocator.getWorkerId()).thenReturn(3L);
        when(allocator.isIssuable(anyLong(), anyLong())).thenReturn(true);

        SnowflakeIDGenImpl gen = new SnowflakeIDGenImpl(allocator);
        long id3 = gen.getId("k").getLongId();
        assertEquals(3L, (id3 >>> 12) & WORKER_ID_MASK, "应使用 workerId=3 的号段位");

        when(allocator.getWorkerId()).thenReturn(7L);   // 重分配为新号 → 自动 rebind
        long id7 = gen.getId("k").getLongId();
        assertEquals(7L, (id7 >>> 12) & WORKER_ID_MASK, "应切换到 workerId=7 的号段位");

        when(allocator.getWorkerId()).thenReturn(-1L);  // fence → fail-fast
        GlobalException ex = assertThrows(GlobalException.class, () -> gen.getId("k"));
        assertEquals(ResultCode.LEAF_WORKER_ID_FENCED.getCode(), ex.getCode());
    }
}
