package com.xy.lucky.gateway.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties({GatewayAuthProperties.class, GatewayRouteProperties.class})
public class GatewayAuthConfiguration {
}
