package com.xy.lucky.logging.trace;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 链路上下文的跨线程/入口语义:传播不丢、根任务补链、执行后不污染原线程。
 */
class TraceContextTest {

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    @Test
    void wrapPropagatesMdcToRunningThreadAndRestoresAfter() throws InterruptedException {
        MDC.put(TraceContext.TRACE_ID, "trace-abc");
        MDC.put(TraceContext.USER_ID, "u1");

        AtomicReference<String> seenTrace = new AtomicReference<>();
        AtomicReference<String> seenUser = new AtomicReference<>();
        Runnable wrapped = TraceContext.wrap(() -> {
            seenTrace.set(MDC.get(TraceContext.TRACE_ID));
            seenUser.set(MDC.get(TraceContext.USER_ID));
        });

        // 在一个「干净」的线程上执行,验证快照被带过去
        Thread worker = new Thread(wrapped);
        worker.start();
        worker.join();

        assertThat(seenTrace.get()).isEqualTo("trace-abc");
        assertThat(seenUser.get()).isEqualTo("u1");
    }

    @Test
    void wrapMintsTraceIdWhenSubmitContextHasNone() throws InterruptedException {
        // 提交线程无 traceId(根任务)
        MDC.clear();
        AtomicReference<String> seen = new AtomicReference<>();
        Runnable wrapped = TraceContext.wrap(() -> seen.set(MDC.get(TraceContext.TRACE_ID)));

        Thread worker = new Thread(wrapped);
        worker.start();
        worker.join();

        assertThat(seen.get()).as("无上游上下文的根任务应现补 traceId").isNotBlank();
    }

    @Test
    void wrapDoesNotPolluteWorkerThreadAfterRun() {
        MDC.put(TraceContext.TRACE_ID, "trace-xyz");
        Runnable wrapped = TraceContext.wrap(() -> {
            /* no-op */
        });
        // 在当前线程直接跑包装体:执行前把当前线程 MDC 记下,执行后应还原为原值(此处即 trace-xyz)
        wrapped.run();
        assertThat(MDC.get(TraceContext.TRACE_ID)).isEqualTo("trace-xyz");
    }

    @Test
    void wrapEntryMintsFreshTraceEachRunAndRestores() {
        MDC.put(TraceContext.TRACE_ID, "outer");
        AtomicReference<String> first = new AtomicReference<>();
        AtomicReference<String> second = new AtomicReference<>();
        Runnable r = TraceContext.wrapEntry(() -> first.compareAndSet(null, MDC.get(TraceContext.TRACE_ID)));
        r.run();
        Runnable r2 = TraceContext.wrapEntry(() -> second.set(MDC.get(TraceContext.TRACE_ID)));
        r2.run();

        assertThat(first.get()).isNotBlank();
        assertThat(second.get()).isNotBlank().isNotEqualTo(first.get()); // 每轮独立
        assertThat(MDC.get(TraceContext.TRACE_ID)).isEqualTo("outer");   // 执行后还原原线程 MDC
    }

    @Test
    void beginClearsStaleAndMintsFresh() {
        MDC.put(TraceContext.TRACE_ID, "stale");
        MDC.put(TraceContext.USER_ID, "leftover");
        TraceContext.begin();
        assertThat(MDC.get(TraceContext.TRACE_ID)).isNotBlank().isNotEqualTo("stale");
        assertThat(MDC.get(TraceContext.USER_ID)).as("begin 应清掉残留").isNull();
    }

    @Test
    void beginInboundSetsTraceUserRequest() {
        MDC.clear();
        TraceContext.beginInbound("user-9", "req-9");
        assertThat(MDC.get(TraceContext.TRACE_ID)).isNotBlank();
        assertThat(MDC.get(TraceContext.USER_ID)).isEqualTo("user-9");
        assertThat(MDC.get(TraceContext.REQUEST_ID)).isEqualTo("req-9");
    }
}
