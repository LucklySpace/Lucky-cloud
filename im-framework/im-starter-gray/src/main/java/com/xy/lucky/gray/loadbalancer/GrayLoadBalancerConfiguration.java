package com.xy.lucky.gray.loadbalancer;

import com.xy.lucky.gray.GrayProperties;
import org.springframework.cloud.loadbalancer.core.ServiceInstanceListSupplier;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;

/** Loaded in each Spring Cloud LoadBalancer child context. */
public class GrayLoadBalancerConfiguration {

    @Bean
    ServiceInstanceListSupplier grayServiceInstanceListSupplier(
            ConfigurableApplicationContext context, GrayProperties properties) {
        ServiceInstanceListSupplier delegate = ServiceInstanceListSupplier.builder()
                .withDiscoveryClient()
                .withCaching()
                .build(context);
        return new GrayServiceInstanceListSupplier(delegate, properties);
    }
}
