package com.xy.lucky.gateway.gray;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.Set;

/**
 * 灰度 / 金丝雀命中判定(网关全局过滤器)。
 *
 * <p>命中优先级:显式头 {@code X-Gray} → uid 白名单 → 按比例放量。命中后把灰度标签写入下游头
 * {@code X-Gray-Tag},由 {@code GrayServiceInstanceListSupplier} 据此筛灰度实例,并随全链路(下游 HTTP、
 * Dubbo RPC)透传。匿名请求(无 uid)只认显式头,比例/白名单一律走稳定版。
 *
 * <p>Order 取 {@code -100}:在 {@code GatewayAuthFilter}(-150)<b>之后</b>,以便读到它写入 exchange 的
 * {@code userId};在负载均衡({@code ReactiveLoadBalancerClientFilter},order 很大)之前,保证选实例时头已就绪。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class GrayGlobalFilter implements GlobalFilter, Ordered {

    /** 与 GatewayAuthFilter 写入 exchange 的键一致。 */
    private static final String USER_ID_ATTRIBUTE = "userId";
    /** 命中后写入 exchange,便于日志/排查。 */
    public static final String GRAY_TAG_ATTRIBUTE = "grayTag";
    private static final int ORDER = -100;

    private final GrayProperties properties;

    @Override
    public int getOrder() {
        return ORDER;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        if (!properties.isEnabled()) {
            return chain.filter(exchange);
        }

        ServerHttpRequest request = exchange.getRequest();
        String tag = resolveGrayTag(exchange, request);
        if (tag == null) {
            return chain.filter(exchange);
        }

        exchange.getAttributes().put(GRAY_TAG_ATTRIBUTE, tag);
        String finalTag = tag;
        ServerHttpRequest mutated = request.mutate()
                .headers(h -> h.set(properties.getTagHeader(), finalTag))
                .build();
        if (log.isDebugEnabled()) {
            log.debug("灰度命中:uid={}, tag={}, path={}", resolveUserId(exchange, request), tag,
                    request.getPath().value());
        }
        return chain.filter(exchange.mutate().request(mutated).build());
    }

    /**
     * @return 命中的灰度标签;未命中返回 {@code null}。
     */
    private String resolveGrayTag(ServerWebExchange exchange, ServerHttpRequest request) {
        // 1) 显式头:QA/内测定向。非 false/0/no 即命中;真值令牌用当前批次 version,其余按头值指定泳道。
        String explicit = request.getHeaders().getFirst(properties.getGrayHeader());
        if (StringUtils.hasText(explicit) && !isNegative(explicit)) {
            return isAffirmative(explicit) ? properties.getVersion() : explicit.trim();
        }

        String userId = resolveUserId(exchange, request);
        if (!StringUtils.hasText(userId)) {
            return null; // 匿名请求:仅认显式头,不参与白名单/比例
        }

        // 2) 用户白名单
        Set<String> whitelist = Set.copyOf(properties.getUidWhitelist());
        if (whitelist.contains(userId)) {
            return properties.getVersion();
        }

        // 3) 按比例放量:稳定哈希取模 100
        int percentage = properties.getPercentage();
        if (percentage > 0 && Math.floorMod(userId.hashCode(), 100) < percentage) {
            return properties.getVersion();
        }
        return null;
    }

    private String resolveUserId(ServerWebExchange exchange, ServerHttpRequest request) {
        // 1) 网关认证注入(HTTP 路由,GatewayAuthFilter 写入 exchange)
        Object attr = exchange.getAttributes().get(USER_ID_ATTRIBUTE);
        if (attr instanceof String s && StringUtils.hasText(s)) {
            return s;
        }
        // 2) 认证注入的下游头
        String headerUid = request.getHeaders().getFirst(properties.getUserHeader());
        if (StringUtils.hasText(headerUid)) {
            return headerUid;
        }
        // 3) WebSocket 握手:/im、/live 鉴权下沉 Netty、无 X-User-Id 头,uid 走查询参数,
        //    据此让 im-connect/im-live 的白名单/比例灰度也生效
        return request.getQueryParams().getFirst(properties.getUidParam());
    }

    private static boolean isNegative(String v) {
        String s = v.trim().toLowerCase();
        return s.equals("false") || s.equals("0") || s.equals("no") || s.equals("off");
    }

    private static boolean isAffirmative(String v) {
        String s = v.trim().toLowerCase();
        return s.equals("true") || s.equals("1") || s.equals("yes") || s.equals("on");
    }
}
