package com.xy.lucky.connect.config;

import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ConnectExecutorConfigTest {

    @Test
    void boundedVirtualExecutorRejectsWithoutQueuingAndReleasesPermit() throws Exception {
        ConnectExecutorConfig.BoundedVirtualThreadExecutor executor =
                new ConnectExecutorConfig.BoundedVirtualThreadExecutor(1);
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch completed = new CountDownLatch(1);

        executor.execute(() -> {
            entered.countDown();
            try {
                release.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        assertThat(entered.await(1, TimeUnit.SECONDS)).isTrue();

        assertThatThrownBy(() -> executor.execute(() -> { }))
                .isInstanceOf(RejectedExecutionException.class);

        release.countDown();
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(1);
        while (System.nanoTime() < deadline) {
            try {
                executor.execute(completed::countDown);
                break;
            } catch (RejectedExecutionException ignored) {
                Thread.onSpinWait();
            }
        }
        assertThat(completed.await(1, TimeUnit.SECONDS)).isTrue();
        executor.shutdownNow();
    }
}
