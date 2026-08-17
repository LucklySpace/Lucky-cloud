package com.xy.lucky.gateway.config;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.context.annotation.Primary;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 网关限流键解析器装配契约（GW-013/015）：
 * ipKeyResolver 必须标 @Primary（Spring 6.1 起按类型注入不再推断参数名），
 * userKeyResolver 在无 X-User-Id 时回退按 IP 计数，避免所有匿名请求落同一桶互相误伤。
 */
class RateLimiterConfigTest {

    private final RateLimiterConfig config = new RateLimiterConfig();

    @Test
    void ipKeyResolverIsPrimary() throws Exception {
        Primary primary = RateLimiterConfig.class
                .getMethod("ipKeyResolver").getAnnotation(Primary.class);
        assertThat(primary).isNotNull();
    }

    @Test
    void ipKeyResolverReturnsIpKey() {
        KeyResolver resolver = config.ipKeyResolver();
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/test").build());

        String key = resolver.resolve(exchange).block();

        assertThat(key).startsWith("ip:");
    }

    @Test
    void userKeyResolverReturnsUserKeyWhenAuthenticated() {
        KeyResolver resolver = config.userKeyResolver();
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/test").header("X-User-Id", "1001").build());

        String key = resolver.resolve(exchange).block();

        assertThat(key).isEqualTo("u:1001");
    }

    @Test
    void userKeyResolverFallsBackToIpWhenAnonymous() {
        KeyResolver resolver = config.userKeyResolver();
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/test").build());

        String key = resolver.resolve(exchange).block();

        assertThat(key).startsWith("ip:");
    }
}
