package com.xy.lucky.transaction;

import org.apache.seata.tm.api.GlobalTransaction;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class DistributedTransactionExecutorTest {

    @Test
    void commitsSuccessfulCallbackAndRollsBackFailure() throws Exception {
        DistributedTransactionProperties properties = new DistributedTransactionProperties();
        properties.setTimeout(Duration.ofSeconds(5));
        properties.setNamePrefix("test");

        GlobalTransaction successful = mock(GlobalTransaction.class);
        DistributedTransactionExecutor successExecutor =
                new DistributedTransactionExecutor(properties, () -> successful);
        assertThat(successExecutor.execute("create-message", () -> "ok")).isEqualTo("ok");
        verify(successful).begin(5_000, "test:create-message");
        verify(successful).commit();
        verify(successful, never()).rollback();

        GlobalTransaction failed = mock(GlobalTransaction.class);
        DistributedTransactionExecutor failureExecutor =
                new DistributedTransactionExecutor(properties, () -> failed);
        assertThatThrownBy(() -> failureExecutor.execute("create-message", () -> {
            throw new IllegalStateException("boom");
        })).isInstanceOf(IllegalStateException.class).hasMessage("boom");
        verify(failed).rollback();
        verify(failed, never()).commit();
    }
}
