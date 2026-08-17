package com.xy.lucky.resilience.autoconfigure;

import com.xy.lucky.resilience.ResilientCallExecutor;
import io.github.resilience4j.bulkhead.BulkheadRegistry;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.springboot3.bulkhead.autoconfigure.BulkheadAutoConfiguration;
import io.github.resilience4j.springboot3.circuitbreaker.autoconfigure.CircuitBreakerAutoConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class ImResilience4jAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    CircuitBreakerAutoConfiguration.class,
                    BulkheadAutoConfiguration.class,
                    ImResilience4jAutoConfiguration.class));

    @Test
    void createsExecutorFromOfficialRegistriesAndBindsStandardProperties() {
        contextRunner.withPropertyValues(
                        "resilience4j.circuitbreaker.configs.default.sliding-window-size=7",
                        "resilience4j.bulkhead.configs.default.max-concurrent-calls=3")
                .run(context -> {
                    assertThat(context).hasSingleBean(ResilientCallExecutor.class);
                    CircuitBreakerRegistry circuitBreakers = context.getBean(CircuitBreakerRegistry.class);
                    BulkheadRegistry bulkheads = context.getBean(BulkheadRegistry.class);
                    assertThat(circuitBreakers.circuitBreaker("test").getCircuitBreakerConfig().getSlidingWindowSize())
                            .isEqualTo(7);
                    assertThat(bulkheads.bulkhead("test").getBulkheadConfig().getMaxConcurrentCalls())
                            .isEqualTo(3);
                });
    }
}
