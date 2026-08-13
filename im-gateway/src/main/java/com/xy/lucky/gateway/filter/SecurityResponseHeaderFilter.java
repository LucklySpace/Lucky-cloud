package com.xy.lucky.gateway.filter;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/** Applies API-safe browser security headers at the single public entry point. */
@Component
public class SecurityResponseHeaderFilter implements GlobalFilter, Ordered {

    private static final String X_CONTENT_TYPE_OPTIONS = "X-Content-Type-Options";
    private static final String X_FRAME_OPTIONS = "X-Frame-Options";
    private static final String REFERRER_POLICY = "Referrer-Policy";
    private static final String PERMISSIONS_POLICY = "Permissions-Policy";
    private static final String STRICT_TRANSPORT_SECURITY = "Strict-Transport-Security";

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        exchange.getResponse().beforeCommit(() -> {
            HttpHeaders headers = exchange.getResponse().getHeaders();
            headers.set(X_CONTENT_TYPE_OPTIONS, "nosniff");
            headers.set(X_FRAME_OPTIONS, "DENY");
            headers.set(REFERRER_POLICY, "no-referrer");
            headers.set(PERMISSIONS_POLICY, "camera=(), microphone=(), geolocation=()");
            headers.remove(HttpHeaders.SERVER);
            if (exchange.getRequest().getSslInfo() != null) {
                headers.set(STRICT_TRANSPORT_SECURITY, "max-age=31536000; includeSubDomains");
            }
            return Mono.empty();
        });
        return chain.filter(exchange);
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }
}
