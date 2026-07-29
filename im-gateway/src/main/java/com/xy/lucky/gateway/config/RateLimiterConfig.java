package com.xy.lucky.gateway.config;

import com.xy.lucky.gateway.utils.IPAddressUtil;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;
import reactor.core.publisher.Mono;

/**
 * 网关限流键解析器（配合路由上的 {@code RequestRateLimiter} + Redis 令牌桶）。
 * <p>
 * 与 Sentinel 的分工：本层做<strong>按 IP / 按用户的细粒度分布式令牌桶</strong>（对单个滥用者精准降速，
 * 全实例经 Redis 共享计数）；Sentinel 网关流控做<strong>按路由的全局 QPS 上限 + 熔断降级</strong>
 * （保护下游、雪崩隔离）。两者互补，不重复计数（一个针对"谁"，一个针对"整条路由"）。
 * <p>
 * Redis 令牌桶依赖网关已具备的响应式 Redis（{@code ReactiveStringRedisTemplate}，由
 * spring-boot-starter-data-redis 在 WebFlux 应用中自动装配）；限流阈值在各路由的 filter 上配置。
 */
@Configuration
public class RateLimiterConfig {

    /** 网关鉴权后注入下游的用户标识头（与 GatewayAuthProperties.userHeader 默认值、im-oss 读取口径一致）。 */
    private static final String USER_HEADER = "X-User-Id";

    /**
     * 按客户端真实 IP 限流。适用于所有路由（尤其无鉴权热点）。
     * IP 取值收口在 {@link IPAddressUtil}：仅在可信代理下采信 X-Real-IP，直连不采信代理头，防伪造绕过。
     *
     * <p>{@code @Primary}：GatewayAutoConfiguration 构造默认 RequestRateLimiter 工厂时按类型注入
     * <b>单个</b> KeyResolver——本类有两个候选，Spring 6.1 起不再从字节码推断参数名做按名匹配，
     * 不标主即启动失败。路由 yml 里的 {@code #{@ipKeyResolver}}/{@code #{@userKeyResolver}} 是
     * SpEL 按名取 bean，不受此影响；IP 维度对全部路由通用，作默认语义正确。
     */
    @Bean
    @org.springframework.context.annotation.Primary
    public KeyResolver ipKeyResolver() {
        return exchange -> Mono.just("ip:" + IPAddressUtil.getIPAddress(exchange.getRequest()));
    }

    /**
     * 按登录用户限流（鉴权后网关注入的 {@code X-User-Id}）。未带用户头时回退到 IP，
     * 避免所有匿名请求落进同一个桶而互相误伤。适用于鉴权后、需按账号维度限速的路由。
     */
    @Bean
    public KeyResolver userKeyResolver() {
        return exchange -> {
            String userId = exchange.getRequest().getHeaders().getFirst(USER_HEADER);
            if (StringUtils.hasText(userId)) {
                return Mono.just("u:" + userId);
            }
            return Mono.just("ip:" + IPAddressUtil.getIPAddress(exchange.getRequest()));
        };
    }
}
