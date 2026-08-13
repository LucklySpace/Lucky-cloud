package com.xy.lucky.gray.autoconfigure;

import com.xy.lucky.gray.GrayProperties;
import com.xy.lucky.gray.GrayRouteDecider;
import com.xy.lucky.gray.gateway.GrayGlobalFilter;
import com.xy.lucky.gray.loadbalancer.GrayLoadBalancerConfiguration;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.cloud.loadbalancer.annotation.LoadBalancerClients;
import org.springframework.context.annotation.Bean;

@AutoConfiguration
@ConditionalOnClass(GlobalFilter.class)
@ConditionalOnProperty(prefix = "lucky.im.gray", name = "enabled", havingValue = "true")
@EnableConfigurationProperties(GrayProperties.class)
@LoadBalancerClients(defaultConfiguration = GrayLoadBalancerConfiguration.class)
public class GrayAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    GrayRouteDecider grayRouteDecider(GrayProperties properties) {
        return new GrayRouteDecider(properties);
    }

    @Bean
    @ConditionalOnMissingBean
    GrayGlobalFilter grayGlobalFilter(GrayProperties properties, GrayRouteDecider routeDecider) {
        return new GrayGlobalFilter(properties, routeDecider);
    }
}
