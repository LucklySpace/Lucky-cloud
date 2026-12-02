package com.xy.lucky.push.provider;

import com.xy.lucky.push.domain.PushDevicePo;
import com.xy.lucky.push.domain.PushTaskPo;
import com.xy.lucky.resilience.ResilientCallExecutor;
import com.xy.lucky.rpc.api.push.enums.PushChannel;
import com.xy.lucky.rpc.api.push.enums.PushResultStatus;
import io.github.resilience4j.bulkhead.Bulkhead;
import io.github.resilience4j.bulkhead.BulkheadConfig;
import io.github.resilience4j.bulkhead.BulkheadRegistry;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class PushProviderGuardTest {

    private CircuitBreakerRegistry circuitBreakerRegistry;
    private BulkheadRegistry bulkheadRegistry;
    private PushProviderGuard guard;
    private StubProvider provider;

    @BeforeEach
    void setUp() {
        CircuitBreakerConfig circuitBreakerConfig = CircuitBreakerConfig.custom()
                .slidingWindowSize(2)
                .minimumNumberOfCalls(2)
                .failureRateThreshold(50)
                .waitDurationInOpenState(Duration.ofMinutes(1))
                .build();
        circuitBreakerRegistry = CircuitBreakerRegistry.of(circuitBreakerConfig);
        bulkheadRegistry = BulkheadRegistry.of(BulkheadConfig.custom()
                .maxConcurrentCalls(1)
                .maxWaitDuration(Duration.ZERO)
                .build());
        guard = new PushProviderGuard(new ResilientCallExecutor(circuitBreakerRegistry, bulkheadRegistry));
        provider = new StubProvider();
    }

    @Test
    void providerFailuresOpenCircuitAndStopCallingProvider() {
        provider.result = ProviderPushResult.failed("UPSTREAM_500", "provider unavailable");

        guard.send(provider, new PushDevicePo(), new PushTaskPo());
        guard.send(provider, new PushDevicePo(), new PushTaskPo());
        ProviderPushResult rejected = guard.send(provider, new PushDevicePo(), new PushTaskPo());

        assertThat(circuitBreakerRegistry.circuitBreaker("push-fcm").getState())
                .isEqualTo(CircuitBreaker.State.OPEN);
        assertThat(rejected.status()).isEqualTo(PushResultStatus.FAILED);
        assertThat(rejected.errorCode()).isEqualTo("CIRCUIT_OPEN");
        assertThat(provider.calls).isEqualTo(2);
    }

    @Test
    void invalidTokenIsACompletedProviderCallNotACircuitFailure() {
        provider.result = ProviderPushResult.invalidToken("UNREGISTERED", "token expired");

        guard.send(provider, new PushDevicePo(), new PushTaskPo());
        guard.send(provider, new PushDevicePo(), new PushTaskPo());

        assertThat(circuitBreakerRegistry.circuitBreaker("push-fcm").getState())
                .isEqualTo(CircuitBreaker.State.CLOSED);
    }

    @Test
    void saturatedBulkheadFailsFastWithoutCallingProvider() {
        Bulkhead bulkhead = bulkheadRegistry.bulkhead("push-fcm");
        assertThat(bulkhead.tryAcquirePermission()).isTrue();
        try {
            ProviderPushResult rejected = guard.send(provider, new PushDevicePo(), new PushTaskPo());

            assertThat(rejected.status()).isEqualTo(PushResultStatus.FAILED);
            assertThat(rejected.errorCode()).isEqualTo("BULKHEAD_FULL");
            assertThat(provider.calls).isZero();
        } finally {
            bulkhead.releasePermission();
        }
    }

    private static final class StubProvider implements PushProvider {

        private ProviderPushResult result = ProviderPushResult.sent("provider-message-id");
        private int calls;

        @Override
        public PushChannel channel() {
            return PushChannel.FCM;
        }

        @Override
        public boolean enabled() {
            return true;
        }

        @Override
        public ProviderPushResult send(PushDevicePo device, PushTaskPo task) {
            calls++;
            return result;
        }
    }
}
