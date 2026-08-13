package com.xy.lucky.gray.gateway;

import com.xy.lucky.gray.GrayProperties;
import com.xy.lucky.gray.GrayRouteDecider;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/** Marks a request with its resolved gray lane before load balancing. */
public final class GrayGlobalFilter implements GlobalFilter, Ordered {

    public static final String GRAY_TAG_ATTRIBUTE = GrayGlobalFilter.class.getName() + ".tag";

    private final GrayProperties properties;
    private final GrayRouteDecider routeDecider;

    public GrayGlobalFilter(GrayProperties properties, GrayRouteDecider routeDecider) {
        this.properties = properties;
        this.routeDecider = routeDecider;
    }

    @Override
    public int getOrder() {
        return -100;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String tag = routeDecider.decide(
                request.getHeaders().getFirst(properties.getRouteHeader()), resolveUserId(exchange));
        if (!StringUtils.hasText(tag)) {
            return chain.filter(exchange);
        }
        exchange.getAttributes().put(GRAY_TAG_ATTRIBUTE, tag);
        ServerHttpRequest routedRequest = request.mutate()
                .headers(headers -> headers.set(properties.getTagHeader(), tag))
                .build();
        return chain.filter(exchange.mutate().request(routedRequest).build());
    }

    private String resolveUserId(ServerWebExchange exchange) {
        Object attribute = exchange.getAttribute(properties.getUserAttribute());
        if (attribute != null && StringUtils.hasText(attribute.toString())) {
            return attribute.toString();
        }
        String userHeader = exchange.getRequest().getHeaders().getFirst(properties.getUserHeader());
        return StringUtils.hasText(userHeader) ? userHeader
                : exchange.getRequest().getQueryParams().getFirst(properties.getUserParameter());
    }
}
