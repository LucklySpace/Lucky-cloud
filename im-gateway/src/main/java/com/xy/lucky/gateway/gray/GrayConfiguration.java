package com.xy.lucky.gateway.gray;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * 灰度发布配置装配:注册 {@link GrayProperties}(供网关命中判定与负载均衡子上下文注入)。
 */
@Configuration
@EnableConfigurationProperties(GrayProperties.class)
public class GrayConfiguration {
}
