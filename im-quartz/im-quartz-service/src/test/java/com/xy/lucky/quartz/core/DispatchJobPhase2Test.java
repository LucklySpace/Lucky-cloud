package com.xy.lucky.quartz.core;

import com.xy.lucky.rpc.api.quartz.enums.TriggerSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.quartz.JobDataMap;
import org.quartz.JobExecutionContext;
import org.quartz.Trigger;
import org.quartz.TriggerKey;

import java.util.Date;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Phase2 纯函数:触发来源判定 / 子任务 ID 解析 / 本节点在途中断(COVER_EARLY)。
 */
class DispatchJobPhase2Test {

    @AfterEach
    void clear() {
        DispatchJob.LOCAL_IN_FLIGHT.clear();
    }

    private static JobExecutionContext contextWithTrigger(String group, Date scheduled, Date actual) {
        JobExecutionContext ctx = mock(JobExecutionContext.class);
        Trigger trigger = mock(Trigger.class);
        when(trigger.getKey()).thenReturn(TriggerKey.triggerKey("t", group));
        when(ctx.getTrigger()).thenReturn(trigger);
        when(ctx.getScheduledFireTime()).thenReturn(scheduled);
        when(ctx.getFireTime()).thenReturn(actual);
        return ctx;
    }

    @Test
    void explicitSourceWinsThenRetryThenGroupThenMisfire() {
        JobDataMap explicit = new JobDataMap();
        explicit.put(DispatchJob.KEY_TRIGGER_SOURCE, TriggerSource.PARENT.getCode());
        assertThat(DispatchJob.resolveSource(contextWithTrigger("MAIN", null, null), explicit, 0)).isEqualTo(TriggerSource.PARENT);

        assertThat(DispatchJob.resolveSource(contextWithTrigger("MAIN", null, null), new JobDataMap(), 2)).isEqualTo(TriggerSource.RETRY);
        assertThat(DispatchJob.resolveSource(contextWithTrigger(DispatchJob.RETRY_GROUP, null, null), new JobDataMap(), 0)).isEqualTo(TriggerSource.RETRY);
        assertThat(DispatchJob.resolveSource(contextWithTrigger(DispatchJob.MANUAL_GROUP, null, null), new JobDataMap(), 0)).isEqualTo(TriggerSource.MANUAL);
        assertThat(DispatchJob.resolveSource(contextWithTrigger(DispatchJob.CHILD_GROUP, null, null), new JobDataMap(), 0)).isEqualTo(TriggerSource.PARENT);

        long now = System.currentTimeMillis();
        assertThat(DispatchJob.resolveSource(contextWithTrigger("MAIN", new Date(now - 120_000), new Date(now)), new JobDataMap(), 0))
                .isEqualTo(TriggerSource.MISFIRE);
        assertThat(DispatchJob.resolveSource(contextWithTrigger("MAIN", new Date(now - 1_000), new Date(now)), new JobDataMap(), 0))
                .isEqualTo(TriggerSource.SCHEDULE);
    }

    @Test
    void parseChildIdsDedupsAndIgnoresGarbage() {
        assertThat(DispatchJob.parseChildIds(null)).isEmpty();
        assertThat(DispatchJob.parseChildIds(" 3, 5,x,3 ,, 7 ")).containsExactly(3L, 5L, 7L);
    }

    @Test
    void coverEarlyInterruptsLocalInFlightOnly() {
        assertThat(DispatchJob.interruptLocal(9L)).isFalse();

        AtomicBoolean cancelled = new AtomicBoolean();
        CompletableFuture<Void> completion = new CompletableFuture<>();
        DispatchJob.InFlightHandle handle = new DispatchJob.InFlightHandle(completion);
        Future<?> worker = new CompletableFuture<Void>() {
            @Override
            public boolean cancel(boolean mayInterruptIfRunning) {
                cancelled.set(mayInterruptIfRunning);
                return true;
            }
        };
        handle.bind(worker);
        DispatchJob.LOCAL_IN_FLIGHT.put(9L, handle);

        assertThat(DispatchJob.isRunningLocally(9L)).isTrue();
        assertThat(DispatchJob.interruptLocal(9L)).isTrue();
        assertThat(cancelled).isTrue();
        // 中断只是请求,真实完成信号未到 → 仍视为在途(下一次判定仍能看到)
        assertThat(DispatchJob.isRunningLocally(9L)).isTrue();
        completion.complete(null);
        assertThat(DispatchJob.isRunningLocally(9L)).isFalse();
        assertThat(DispatchJob.interruptLocal(9L)).isFalse();
    }
}
