package com.xy.lucky.resilience.autoconfigure;

import com.xy.lucky.resilience.ResilientCallExecutor;
import io.github.resilience4j.bulkhead.BulkheadRegistry;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;

/**
 * Resilience4j 出口调用自动配置。不扫描业务包，也不创建隐式重试。
 */
@AutoConfiguration(afterName = {
        "io.github.resilience4j.springboot3.circuitbreaker.autoconfigure.CircuitBreakerAutoConfiguration",
        "io.github.resilience4j.springboot3.bulkhead.autoconfigure.BulkheadAutoConfiguration"
})
@ConditionalOnClass({CircuitBreakerRegistry.class, BulkheadRegistry.class})
@ConditionalOnBean({CircuitBreakerRegistry.class, BulkheadRegistry.class})
public class ImResilience4jAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    ResilientCallExecutor resilientCallExecutor(CircuitBreakerRegistry circuitBreakerRegistry,
                                                 BulkheadRegistry bulkheadRegistry) {
        return new ResilientCallExecutor(circuitBreakerRegistry, bulkheadRegistry);
    }
}
