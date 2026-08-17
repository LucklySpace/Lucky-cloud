package com.xy.lucky.resilience;

import io.github.resilience4j.bulkhead.Bulkhead;
import io.github.resilience4j.bulkhead.BulkheadConfig;
import io.github.resilience4j.bulkhead.BulkheadFullException;
import io.github.resilience4j.bulkhead.BulkheadRegistry;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ResilientCallExecutorTest {

    @Test
    void opensCircuitAndPreservesCheckedException() {
        CircuitBreakerConfig circuitConfig = CircuitBreakerConfig.custom()
                .failureRateThreshold(50)
                .minimumNumberOfCalls(2)
                .slidingWindowSize(2)
                .waitDurationInOpenState(Duration.ofMinutes(1))
                .build();
        ResilientCallExecutor executor = executor(circuitConfig, BulkheadConfig.ofDefaults());

        assertThatThrownBy(() -> executor.execute("sms-aliyun", () -> {
            throw new TestException("down");
        })).isInstanceOf(TestException.class);
        assertThatThrownBy(() -> executor.execute("sms-aliyun", () -> {
            throw new TestException("down");
        })).isInstanceOf(TestException.class);
        assertThatThrownBy(() -> executor.execute("sms-aliyun", () -> "never"))
                .isInstanceOf(CallNotPermittedException.class);
    }

    @Test
    void rejectsConcurrentCallWithoutRecordingCircuitFailure() throws Exception {
        BulkheadConfig bulkheadConfig = BulkheadConfig.custom()
                .maxConcurrentCalls(1)
                .maxWaitDuration(Duration.ZERO)
                .build();
        CircuitBreakerRegistry circuitRegistry = CircuitBreakerRegistry.ofDefaults();
        BulkheadRegistry bulkheadRegistry = BulkheadRegistry.of(bulkheadConfig);
        ResilientCallExecutor executor = new ResilientCallExecutor(circuitRegistry, bulkheadRegistry);
        Bulkhead bulkhead = bulkheadRegistry.bulkhead("push-fcm");
        bulkhead.acquirePermission();
        try {
            assertThatThrownBy(() -> executor.execute("push-fcm", () -> "never"))
                    .isInstanceOf(BulkheadFullException.class);
            assertThat(circuitRegistry.circuitBreaker("push-fcm").getMetrics().getNumberOfFailedCalls()).isZero();
        } finally {
            bulkhead.onComplete();
        }
    }

    private ResilientCallExecutor executor(CircuitBreakerConfig circuitConfig, BulkheadConfig bulkheadConfig) {
        return new ResilientCallExecutor(
                CircuitBreakerRegistry.of(circuitConfig),
                BulkheadRegistry.of(bulkheadConfig));
    }

    private static final class TestException extends Exception {

        private TestException(String message) {
            super(message);
        }
    }
}
