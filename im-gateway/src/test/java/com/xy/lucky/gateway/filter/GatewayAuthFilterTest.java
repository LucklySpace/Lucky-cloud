package com.xy.lucky.gateway.filter;

import com.xy.lucky.core.utils.AuthTokenKeys;
import com.xy.lucky.core.utils.JwtUtil;
import com.xy.lucky.gateway.auth.TokenAuthCache;
import com.xy.lucky.gateway.config.GatewayAuthProperties;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.data.redis.core.ReactiveValueOperations;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * 网关令牌版本校验：改密码 / 强制全端登出（im-auth incrementVersion）后，版本落后的旧令牌必须在网关被拒，
 * 而不是通行至自然过期。黑名单与防重放在此关闭以隔离版本逻辑。
 */
class GatewayAuthFilterTest {

    private static final String USER_ID = "1001";

    @SuppressWarnings("unchecked")
    private ReactiveStringRedisTemplate redisReturningVersion(String versionValue) {
        ReactiveStringRedisTemplate redis = mock(ReactiveStringRedisTemplate.class);
        ReactiveValueOperations<String, String> valueOps = mock(ReactiveValueOperations.class);
        when(redis.opsForValue()).thenReturn(valueOps);
        when(valueOps.get(AuthTokenKeys.versionKey(USER_ID)))
                .thenReturn(versionValue == null ? Mono.empty() : Mono.just(versionValue));
        return redis;
    }

    /**
     * 这些用例专测完整校验路径，故用禁用的鉴权缓存，避免缓存命中短路验签/黑名单/版本校验。
     */
    private static TokenAuthCache noCache() {
        GatewayAuthProperties disabled = new GatewayAuthProperties();
        disabled.getAuth().setTokenCacheEnabled(false);
        return new TokenAuthCache(disabled);
    }

    private GatewayAuthProperties versionOnlyProperties() {
        GatewayAuthProperties properties = new GatewayAuthProperties();
        properties.setEnabled(true);
        GatewayAuthProperties.Auth auth = properties.getAuth();
        auth.setEnabled(true);
        auth.setCheckBlacklistEnabled(false);      // 隔离：不走黑名单读
        auth.setReplayProtectionEnabled(false);    // 隔离：不校验 nonce/时间戳
        auth.setCheckTokenVersionEnabled(true);
        return properties;
    }

    private MockServerWebExchange exchangeWithToken(String token) {
        MockServerHttpRequest request = MockServerHttpRequest
                .get("/api/message/list")
                .header("Authorization", "Bearer " + token)
                .build();
        return MockServerWebExchange.from(request);
    }

    @Test
    void rejectsTokenWhoseVersionIsBelowCurrent() {
        // 令牌签发于版本 0，之后用户版本已递增到 1 → 该令牌应被网关拒绝
        String staleToken = JwtUtil.createToken(USER_ID, 0L, 30, ChronoUnit.MINUTES);
        GatewayAuthFilter filter = new GatewayAuthFilter(versionOnlyProperties(), redisReturningVersion("1"), noCache());
        GatewayFilterChain chain = mock(GatewayFilterChain.class);

        MockServerWebExchange exchange = exchangeWithToken(staleToken);
        filter.filter(exchange, chain).block();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        verify(chain, never()).filter(any());
    }

    @Test
    void allowsTokenWhoseVersionMatchesCurrent() {
        String freshToken = JwtUtil.createToken(USER_ID, 2L, 30, ChronoUnit.MINUTES);
        GatewayAuthFilter filter = new GatewayAuthFilter(versionOnlyProperties(), redisReturningVersion("2"), noCache());
        GatewayFilterChain chain = mock(GatewayFilterChain.class);
        when(chain.filter(any())).thenReturn(Mono.empty());

        filter.filter(exchangeWithToken(freshToken), chain).block();

        ArgumentCaptor<ServerWebExchange> captor = ArgumentCaptor.forClass(ServerWebExchange.class);
        verify(chain).filter(captor.capture());
        // 通过后网关注入受下游信任的 X-User-Id
        assertThat(captor.getValue().getRequest().getHeaders().getFirst("X-User-Id")).isEqualTo(USER_ID);
    }

    @Test
    void allowsTokenWhenNoVersionKeyPresent() {
        // 从未递增过版本（Redis 无键）= 版本 0，老部署/普通用户须平滑通行，不能误拒
        String token = JwtUtil.createToken(USER_ID, 0L, 30, ChronoUnit.MINUTES);
        GatewayAuthFilter filter = new GatewayAuthFilter(versionOnlyProperties(), redisReturningVersion(null), noCache());
        GatewayFilterChain chain = mock(GatewayFilterChain.class);
        when(chain.filter(any())).thenReturn(Mono.empty());

        filter.filter(exchangeWithToken(token), chain).block();

        verify(chain).filter(any());
    }

    @Test
    void skipsVersionCheckWhenDisabled() {
        // 关掉开关：即便版本落后也不拦（运维在 Redis 异常时可临时降级），且不读 Redis
        String staleToken = JwtUtil.createToken(USER_ID, 0L, 30, ChronoUnit.MINUTES);
        GatewayAuthProperties properties = versionOnlyProperties();
        properties.getAuth().setCheckTokenVersionEnabled(false);

        ReactiveStringRedisTemplate redis = mock(ReactiveStringRedisTemplate.class);
        GatewayAuthFilter filter = new GatewayAuthFilter(properties, redis, noCache());
        GatewayFilterChain chain = mock(GatewayFilterChain.class);
        when(chain.filter(any())).thenReturn(Mono.empty());

        filter.filter(exchangeWithToken(staleToken), chain).block();

        verify(chain).filter(any());
        verify(redis, never()).opsForValue();
    }

    @Test
    void allowsGatewaySwaggerDocsWithoutToken() {
        GatewayAuthProperties properties = versionOnlyProperties();
        ReactiveStringRedisTemplate redis = mock(ReactiveStringRedisTemplate.class);
        GatewayAuthFilter filter = new GatewayAuthFilter(properties, redis, noCache());
        GatewayFilterChain chain = mock(GatewayFilterChain.class);
        when(chain.filter(any())).thenReturn(Mono.empty());

        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest
                .get("/system/v3/api-docs?group=default")
                .build());
        filter.filter(exchange, chain).block();

        verify(chain).filter(any());
        verify(redis, never()).hasKey(anyString());
    }

    @Test
    void delegatesSystemAdminAuthenticationWithoutOpeningOtherRoutes() {
        GatewayAuthProperties properties = versionOnlyProperties();
        properties.getAuth().getDelegatedPaths().add("/system/api/**");
        properties.getAuth().getDelegatedPaths().add("/system/auth/**");
        ReactiveStringRedisTemplate redis = mock(ReactiveStringRedisTemplate.class);
        GatewayAuthFilter filter = new GatewayAuthFilter(properties, redis, noCache());
        GatewayFilterChain chain = mock(GatewayFilterChain.class);
        when(chain.filter(any())).thenReturn(Mono.empty());

        MockServerWebExchange loginExchange = MockServerWebExchange.from(MockServerHttpRequest
                .post("/system/auth/api/v1/auth/login")
                .build());
        filter.filter(loginExchange, chain).block();

        verify(chain).filter(loginExchange);

        MockServerWebExchange profileExchange = MockServerWebExchange.from(MockServerHttpRequest
                .get("/system/auth/api/v1/auth/me")
                .build());
        filter.filter(profileExchange, chain).block();

        verify(chain).filter(profileExchange);

        MockServerWebExchange clientApiExchange = MockServerWebExchange.from(MockServerHttpRequest
                .get("/message/api/v1/messages")
                .build());
        filter.filter(clientApiExchange, chain).block();

        assertThat(clientApiExchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        verify(chain, never()).filter(clientApiExchange);
        verify(redis, never()).hasKey(anyString());
    }

    @Test
    void allowsSwaggerTryoutWithoutTokenWhenEnabled() {
        GatewayAuthProperties properties = versionOnlyProperties();
        properties.getAuth().setSwaggerTryoutBypassEnabled(true);
        properties.getAuth().setSwaggerTryoutUserId(USER_ID);
        ReactiveStringRedisTemplate redis = mock(ReactiveStringRedisTemplate.class);
        GatewayAuthFilter filter = new GatewayAuthFilter(properties, redis, noCache());
        GatewayFilterChain chain = mock(GatewayFilterChain.class);
        when(chain.filter(any())).thenReturn(Mono.empty());

        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest
                .get("/system/api/v1/im-admin/dashboard/overview")
                .header("Referer", "http://localhost:9191/doc.html")
                .build());
        filter.filter(exchange, chain).block();

        ArgumentCaptor<ServerWebExchange> captor = ArgumentCaptor.forClass(ServerWebExchange.class);
        verify(chain).filter(captor.capture());
        assertThat(captor.getValue().getRequest().getHeaders().getFirst("X-User-Id")).isEqualTo(USER_ID);
        verify(redis, never()).hasKey(anyString());
    }

    @Test
    void rejectsMissingTokenWithoutSwaggerRefererEvenWhenTryoutBypassEnabled() {
        GatewayAuthProperties properties = versionOnlyProperties();
        properties.getAuth().setSwaggerTryoutBypassEnabled(true);
        properties.getAuth().setSwaggerTryoutUserId(USER_ID);
        ReactiveStringRedisTemplate redis = mock(ReactiveStringRedisTemplate.class);
        GatewayAuthFilter filter = new GatewayAuthFilter(properties, redis, noCache());
        GatewayFilterChain chain = mock(GatewayFilterChain.class);

        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest
                .get("/system/api/v1/im-admin/dashboard/overview")
                .build());
        filter.filter(exchange, chain).block();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        verify(chain, never()).filter(any());
    }
}
