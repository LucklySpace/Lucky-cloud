package com.xy.lucky.gateway.filter;

import com.xy.lucky.gateway.config.GatewayAuthProperties;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.data.redis.core.ReactiveValueOperations;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import reactor.core.publisher.Mono;

import java.net.InetSocketAddress;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BlackListFilterTest {

    private static final String IP = "192.0.2.10";
    private static final String PATH = "/business/api/v1/chat/read";
    private static final String PREFIX = "im-gateway:ip:guard:";
    private static final String BAN_KEY = PREFIX + "ban:" + IP;
    private static final String COUNTER_KEY = PREFIX + "cnt:" + IP + "::business:api:v1:chat:read";
    private static final String VIOLATION_KEY = PREFIX + "violations:" + IP;

    private record RedisFixture(
            ReactiveStringRedisTemplate redis,
            ReactiveValueOperations<String, String> values) {
    }

    @SuppressWarnings("unchecked")
    private RedisFixture redisFixture() {
        ReactiveStringRedisTemplate redis = mock(ReactiveStringRedisTemplate.class);
        ReactiveValueOperations<String, String> values = mock(ReactiveValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        when(redis.hasKey(BAN_KEY)).thenReturn(Mono.just(false));
        when(redis.expire(anyString(), any(Duration.class))).thenReturn(Mono.just(true));
        when(values.set(anyString(), anyString(), any(Duration.class))).thenReturn(Mono.just(true));
        return new RedisFixture(redis, values);
    }

    private GatewayAuthProperties properties(long maxRequests, long banAfterViolations) {
        GatewayAuthProperties properties = new GatewayAuthProperties();
        properties.setEnabled(true);
        GatewayAuthProperties.IpGuard guard = properties.getIpGuard();
        guard.setEnabled(true);
        guard.setWindowSeconds(5);
        guard.setMaxRequests(maxRequests);
        guard.setBanAfterViolations(banAfterViolations);
        guard.setViolationWindowSeconds(300);
        guard.setBanSeconds(600);
        return properties;
    }

    private MockServerWebExchange exchange() {
        return MockServerWebExchange.from(MockServerHttpRequest.post(PATH)
                .remoteAddress(new InetSocketAddress(IP, 12345))
                .build());
    }

    @Test
    void allowsRequestWithinCurrentWindowLimit() {
        RedisFixture fixture = redisFixture();
        when(fixture.values().increment(COUNTER_KEY)).thenReturn(Mono.just(20L));
        GatewayFilterChain chain = mock(GatewayFilterChain.class);
        when(chain.filter(any())).thenReturn(Mono.empty());

        new BlackListFilter(properties(20, 5), fixture.redis()).filter(exchange(), chain).block();

        verify(chain).filter(any());
        verify(fixture.values(), never()).increment(VIOLATION_KEY);
    }

    @Test
    void firstBurstReturns429WithoutBanningWholeIp() {
        RedisFixture fixture = redisFixture();
        when(fixture.values().increment(COUNTER_KEY)).thenReturn(Mono.just(21L));
        when(fixture.values().increment(VIOLATION_KEY)).thenReturn(Mono.just(1L));
        GatewayFilterChain chain = mock(GatewayFilterChain.class);
        MockServerWebExchange exchange = exchange();

        new BlackListFilter(properties(20, 5), fixture.redis()).filter(exchange, chain).block();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        assertThat(exchange.getResponse().getHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isEqualTo("5");
        verify(chain, never()).filter(any());
        verify(fixture.values(), never()).set(eq(BAN_KEY), anyString(), any(Duration.class));
        verify(fixture.redis()).expire(eq(VIOLATION_KEY), eq(Duration.ofSeconds(300)));
    }

    @Test
    void extraRequestsInSameBurstDoNotAccumulateMoreViolations() {
        RedisFixture fixture = redisFixture();
        when(fixture.values().increment(COUNTER_KEY)).thenReturn(Mono.just(22L));
        GatewayFilterChain chain = mock(GatewayFilterChain.class);
        MockServerWebExchange exchange = exchange();

        new BlackListFilter(properties(20, 5), fixture.redis()).filter(exchange, chain).block();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        verify(fixture.values(), never()).increment(VIOLATION_KEY);
        verify(fixture.values(), never()).set(eq(BAN_KEY), anyString(), any(Duration.class));
    }

    @Test
    void bansOnlyAfterConfiguredNumberOfIndependentViolations() {
        RedisFixture fixture = redisFixture();
        when(fixture.values().increment(COUNTER_KEY)).thenReturn(Mono.just(21L));
        when(fixture.values().increment(VIOLATION_KEY)).thenReturn(Mono.just(5L));
        GatewayFilterChain chain = mock(GatewayFilterChain.class);
        MockServerWebExchange exchange = exchange();

        new BlackListFilter(properties(20, 5), fixture.redis()).filter(exchange, chain).block();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        verify(fixture.values()).set(BAN_KEY, "1", Duration.ofSeconds(600));
        verify(chain, never()).filter(any());
    }

    @Test
    void zeroBanThresholdDisablesAutomaticIpBan() {
        RedisFixture fixture = redisFixture();
        when(fixture.values().increment(COUNTER_KEY)).thenReturn(Mono.just(201L));
        GatewayFilterChain chain = mock(GatewayFilterChain.class);
        MockServerWebExchange exchange = exchange();

        new BlackListFilter(properties(200, 0), fixture.redis()).filter(exchange, chain).block();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        verify(fixture.values(), never()).increment(VIOLATION_KEY);
        verify(fixture.values(), never()).set(eq(BAN_KEY), anyString(), any(Duration.class));
    }

    @Test
    void allowsGatewaySwaggerDocsWithoutIpRateLimit() {
        RedisFixture fixture = redisFixture();
        GatewayFilterChain chain = mock(GatewayFilterChain.class);
        when(chain.filter(any())).thenReturn(Mono.empty());
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest
                .get("/system/v3/api-docs?group=default")
                .remoteAddress(new InetSocketAddress(IP, 12345))
                .build());

        new BlackListFilter(properties(20, 5), fixture.redis()).filter(exchange, chain).block();

        verify(chain).filter(any());
        verify(fixture.redis(), never()).hasKey(anyString());
        verify(fixture.values(), never()).increment(anyString());
    }
}
