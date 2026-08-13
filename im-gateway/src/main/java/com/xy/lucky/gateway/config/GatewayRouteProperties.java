package com.xy.lucky.gateway.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "lucky.im.gateway.route-cache")
public class GatewayRouteProperties {

    private String dataId = "gateway-routes-web.yml";
    private String group = "DEFAULT_GROUP";
    private long timeoutMs = 5000L;
}
