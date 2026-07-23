package com.xy.lucky.message.message.outbox;

import com.xy.lucky.domain.po.ImOutboxPo;
import com.xy.lucky.rpc.api.database.outbox.ImOutboxDubboService;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OutboxBatchInserterTest {

    private OutboxBatchInserter newInserter(ImOutboxDubboService svc, boolean enabled) {
        OutboxBatchInserter inserter = new OutboxBatchInserter();
        ReflectionTestUtils.setField(inserter, "outboxDubboService", svc);
        ReflectionTestUtils.setField(inserter, "enabled", enabled);
        ReflectionTestUtils.setField(inserter, "batchSize", 256);
        ReflectionTestUtils.setField(inserter, "flushIntervalMs", 5L);
        ReflectionTestUtils.setField(inserter, "maxWaitMs", 3000L);
        ReflectionTestUtils.setField(inserter, "queueCapacity", 10000);
        return inserter;
    }

    @Test
    void submitShouldBatchInsertsAndCompleteAll() throws Exception {
        ImOutboxDubboService svc = mock(ImOutboxDubboService.class);
        AtomicInteger totalInserted = new AtomicInteger();
        when(svc.createBatch(anyList())).thenAnswer(inv -> {
            List<?> list = inv.getArgument(0);
            totalInserted.addAndGet(list.size());
            return true;
        });
        OutboxBatchInserter inserter = newInserter(svc, true);
        inserter.init();
        try {
            int n = 200;
            ExecutorService pool = Executors.newFixedThreadPool(16);
            List<Future<Boolean>> futures = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                final long id = i;
                futures.add(pool.submit(() -> inserter.submit(new ImOutboxPo().setId(id))));
            }
            for (Future<Boolean> f : futures) {
                assertThat(f.get(5, TimeUnit.SECONDS)).isTrue();
            }
            pool.shutdown();
            // 所有记录都落库，且走的是批量而非单条
            assertThat(totalInserted.get()).isEqualTo(n);
            verify(svc, atLeastOnce()).createBatch(anyList());
            verify(svc, never()).create(any());
        } finally {
            inserter.shutdown();
        }
    }

    @Test
    void batchFailureShouldRetrySameRecordDirectly() {
        ImOutboxDubboService svc = mock(ImOutboxDubboService.class);
        when(svc.createBatch(anyList())).thenReturn(false);
        when(svc.create(any())).thenReturn(true);
        OutboxBatchInserter inserter = newInserter(svc, true);
        inserter.init();
        try {
            ImOutboxPo po = new ImOutboxPo().setId(1L).setShardKey(10L);
            assertThat(inserter.submit(po)).isTrue();
            verify(svc).create(po);
        } finally {
            inserter.shutdown();
        }
    }

    @Test
    void duplicateOnDirectRetryShouldConfirmPreviouslyCommittedRecord() {
        ImOutboxDubboService svc = mock(ImOutboxDubboService.class);
        when(svc.createBatch(anyList())).thenReturn(false);
        when(svc.create(any())).thenReturn(false);
        when(svc.queryOneByShard(1L, 10L)).thenReturn(new ImOutboxPo().setId(1L).setShardKey(10L));
        OutboxBatchInserter inserter = newInserter(svc, true);
        inserter.init();
        try {
            assertThat(inserter.submit(new ImOutboxPo().setId(1L).setShardKey(10L))).isTrue();
            verify(svc).queryOneByShard(1L, 10L);
        } finally {
            inserter.shutdown();
        }
    }

    @Test
    void disabledShouldFallbackToSingleInsert() {
        ImOutboxDubboService svc = mock(ImOutboxDubboService.class);
        when(svc.create(any())).thenReturn(true);
        OutboxBatchInserter inserter = newInserter(svc, false);
        inserter.init();
        assertThat(inserter.submit(new ImOutboxPo().setId(1L))).isTrue();
        verify(svc).create(any());
        verify(svc, never()).createBatch(anyList());
    }
}
