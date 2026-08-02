package com.xy.lucky.gateway.filter;

import com.xy.lucky.gateway.config.GatewayAuthProperties;
import com.xy.lucky.gateway.utils.IPAddressUtil;
import com.xy.lucky.gateway.utils.ResponseUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.time.Duration;

@Slf4j
@Component
@RequiredArgsConstructor
public class BlackListFilter implements GlobalFilter, Ordered {

    private static final String KEY_PREFIX = "im-gateway:ip:guard:";
    private static final AntPathMatcher PATH_MATCHER = new AntPathMatcher();
    private static final int ORDER = -200;

    private enum RateLimitDecision {
        ALLOWED,
        RATE_LIMITED,
        BANNED
    }

    private final GatewayAuthProperties properties;
    private final ReactiveStringRedisTemplate reactiveStringRedisTemplate;

    @Override
    public int getOrder() {
        return ORDER;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        GatewayAuthProperties.IpGuard config = properties.getIpGuard();
        if (!properties.isEnabled() || !config.isEnabled()) {
            return chain.filter(exchange);
        }

        String path = exchange.getRequest().getPath().value();
        if (isIgnored(path) || isSwaggerRequest(path)) {
            return chain.filter(exchange);
        }

        String ip = IPAddressUtil.getIPAddress(exchange.getRequest(), config.getTrustedProxies());
        if (!StringUtils.hasText(ip)) {
            return chain.filter(exchange);
        }

        String banKey = KEY_PREFIX + "ban:" + ip;
        return reactiveStringRedisTemplate.hasKey(banKey)
                .flatMap(banned -> {
                    if (Boolean.TRUE.equals(banned)) {
                        log.warn("网关拒绝封禁 IP: event=gateway.ip_guard action=reject status=banned ip={} path={}",
                                ip, path);
                        return ResponseUtil.writeJson(exchange, HttpStatus.FORBIDDEN, "IP_BANNED");
                    }
                    return checkRateLimit(ip, path)
                            .flatMap(decision -> switch (decision) {
                                case ALLOWED -> chain.filter(exchange);
                                case RATE_LIMITED -> {
                                    exchange.getResponse().getHeaders().set(
                                            HttpHeaders.RETRY_AFTER,
                                            String.valueOf(Math.max(1L, config.getWindowSeconds())));
                                    yield ResponseUtil.writeJson(
                                            exchange, HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED");
                                }
                                case BANNED -> ResponseUtil.writeJson(
                                        exchange, HttpStatus.FORBIDDEN, "IP_BANNED");
                            });
                })
                .onErrorResume(ex -> {
                    log.error("IP 频控校验异常: event=gateway.ip_guard action=check status=degraded ip={} path={} reason={}",
                            ip, path, ex.getMessage(), ex);
                    return chain.filter(exchange);
                });
    }

    private Mono<RateLimitDecision> checkRateLimit(String ip, String path) {
        GatewayAuthProperties.IpGuard config = properties.getIpGuard();
        String safePath = path.replace('/', ':');
        String counterKey = KEY_PREFIX + "cnt:" + ip + ":" + safePath;

        return reactiveStringRedisTemplate.opsForValue().increment(counterKey)
                .defaultIfEmpty(1L)
                .flatMap(current -> {
                    if (current != null && current == 1L) {
                        return reactiveStringRedisTemplate.expire(counterKey, Duration.ofSeconds(config.getWindowSeconds()))
                                .thenReturn(current);
                    }
                    return Mono.just(current);
                })
                .flatMap(current -> {
                    if (current == null || current <= config.getMaxRequests()) {
                        return Mono.just(RateLimitDecision.ALLOWED);
                    }

                    // 同一计数窗口只在第一次越线时累计一次违规，避免并发突发瞬间累满封禁阈值。
                    if (current == config.getMaxRequests() + 1L && config.getBanAfterViolations() > 0L) {
                        return registerViolation(ip, config);
                    }
                    return Mono.just(RateLimitDecision.RATE_LIMITED);
                });
    }

    private Mono<RateLimitDecision> registerViolation(String ip, GatewayAuthProperties.IpGuard config) {
        String violationKey = KEY_PREFIX + "violations:" + ip;
        String banKey = KEY_PREFIX + "ban:" + ip;

        return reactiveStringRedisTemplate.opsForValue().increment(violationKey)
                .defaultIfEmpty(1L)
                .flatMap(violations -> {
                    Mono<Long> withExpiry;
                    if (violations == 1L) {
                        withExpiry = reactiveStringRedisTemplate
                                .expire(violationKey, Duration.ofSeconds(
                                        Math.max(1L, config.getViolationWindowSeconds())))
                                .thenReturn(violations);
                    } else {
                        withExpiry = Mono.just(violations);
                    }
                    return withExpiry;
                })
                .flatMap(violations -> {
                    if (violations < config.getBanAfterViolations()) {
                        log.warn("IP 请求触发限流: event=gateway.ip_guard action=rate-limit status=limited ip={} violations={} threshold={}",
                                ip, violations, config.getBanAfterViolations());
                        return Mono.just(RateLimitDecision.RATE_LIMITED);
                    }
                    log.warn("IP 连续触发限流并封禁: event=gateway.ip_guard action=ban status=banned ip={} violations={} banSeconds={}",
                            ip, violations, config.getBanSeconds());
                    return reactiveStringRedisTemplate.opsForValue()
                            .set(banKey, "1", Duration.ofSeconds(Math.max(1L, config.getBanSeconds())))
                            .thenReturn(RateLimitDecision.BANNED);
                });
    }

    private boolean isIgnored(String path) {
        return properties.getIgnore().stream().anyMatch(pattern -> PATH_MATCHER.match(pattern, path));
    }

    private boolean isSwaggerRequest(String path) {
        return "/doc.html".equals(path)
                || "/swagger-ui.html".equals(path)
                || PATH_MATCHER.match("/swagger-ui/**", path)
                || PATH_MATCHER.match("/webjars/**", path)
                || PATH_MATCHER.match("/swagger-resources/**", path)
                || "/v3/api-docs".equals(path)
                || PATH_MATCHER.match("/v3/api-docs/**", path)
                || PATH_MATCHER.match("/*/v3/api-docs", path)
                || PATH_MATCHER.match("/*/v3/api-docs/**", path);
    }
}
