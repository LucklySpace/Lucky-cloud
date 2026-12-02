package com.xy.lucky.platform.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 缓存失效须挂到事务提交后：事务内失效会被使用端回源写回旧快照，回滚时更不该失效；无事务则立即执行。
 */
class StickerServiceAfterCommitTest {

    @AfterEach
    void cleanUp() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void shouldRunImmediatelyWithoutTransaction() {
        AtomicInteger runs = new AtomicInteger();
        StickerService.afterCommit(runs::incrementAndGet);
        assertThat(runs.get()).isEqualTo(1);
    }

    @Test
    void shouldDeferUntilCommitInsideTransaction() {
        TransactionSynchronizationManager.initSynchronization();
        AtomicInteger runs = new AtomicInteger();

        StickerService.afterCommit(runs::incrementAndGet);
        assertThat(runs.get()).isZero(); // 事务内不执行

        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
        assertThat(runs.get()).isEqualTo(1);
    }

    @Test
    void shouldNotRunWhenTransactionRollsBack() {
        TransactionSynchronizationManager.initSynchronization();
        AtomicInteger runs = new AtomicInteger();

        StickerService.afterCommit(runs::incrementAndGet);
        // 回滚：只触发 afterCompletion(ROLLED_BACK)，不触发 afterCommit
        TransactionSynchronizationManager.getSynchronizations()
                .forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));
        assertThat(runs.get()).isZero();
    }
}
