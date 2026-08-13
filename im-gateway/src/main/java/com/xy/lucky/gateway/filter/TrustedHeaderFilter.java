package com.xy.lucky.gateway.filter;

import com.xy.lucky.gateway.config.GatewayAuthProperties;
import com.xy.lucky.gateway.gray.GrayProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Removes identity and routing headers that may only be produced by the gateway.
 *
 * <p>This filter always runs, including for public paths. Authentication filters can then add
 * verified values without risking a client-supplied value reaching a downstream service.</p>
 */
@Component
@RequiredArgsConstructor
public class TrustedHeaderFilter implements GlobalFilter, Ordered {

    static final int ORDER = -300;

    private final GatewayAuthProperties authProperties;
    private final GrayProperties grayProperties;

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest().mutate()
                .headers(headers -> {
                    headers.remove(authProperties.getAuth().getUserHeader());
                    headers.remove(grayProperties.getTagHeader());
                })
                .build();
        return chain.filter(exchange.mutate().request(request).build());
    }

    @Override
    public int getOrder() {
        return ORDER;
    }
}
