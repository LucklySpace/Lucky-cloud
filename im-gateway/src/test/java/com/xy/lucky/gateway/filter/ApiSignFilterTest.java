package com.xy.lucky.gateway.filter;

import com.xy.lucky.gateway.config.GatewayAuthProperties;
import com.xy.lucky.gateway.utils.SignUtils;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.data.redis.core.ReactiveValueOperations;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import reactor.core.publisher.Mono;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 网关接口签名验签端到端（ApiSignFilter，对应 GW-060~065）。
 * 此前仅 {@code SignUtilsTest} 覆盖纯函数，此处补过滤器级：错误签名/时间戳超时/nonce 重放/复杂 JSON 拒绝/413。
 */
class ApiSignFilterTest {

    private static final String SECRET = "secret123";
    private static final String APP_ID = "app1";

    private ReactiveStringRedisTemplate redisWithSecret(String secret) {
        ReactiveStringRedisTemplate redis = mock(ReactiveStringRedisTemplate.class);
        ReactiveValueOperations<String, String> valueOps = mock(ReactiveValueOperations.class);
        when(redis.opsForValue()).thenReturn(valueOps);
        when(valueOps.get("auth:sign:secret:" + APP_ID)).thenReturn(Mono.just(secret));
        when(valueOps.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(Mono.just(true));
        return redis;
    }

    private GatewayAuthProperties signEnabledProperties() {
        GatewayAuthProperties properties = new GatewayAuthProperties();
        properties.setEnabled(true);
        properties.getSign().setEnabled(true);
        return properties;
    }

    private long nowSeconds() {
        return System.currentTimeMillis() / 1000L;
    }

    @Test
    void validSignaturePassesAndReleasesToChain() {
        long ts = nowSeconds();
        Map<String, Object> params = Map.of("appId", APP_ID, "nonce", "n1", "timestamp", String.valueOf(ts));
        String sign = SignUtils.calculateSign(params, SECRET);

        ApiSignFilter filter = new ApiSignFilter(signEnabledProperties(), redisWithSecret(SECRET), new ObjectMapper());
        GatewayFilterChain chain = mock(GatewayFilterChain.class);
        when(chain.filter(any())).thenReturn(Mono.empty());

        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest
                .get("/api/signed/path")
                .queryParam("appId", APP_ID)
                .queryParam("nonce", "n1")
                .queryParam("timestamp", String.valueOf(ts))
                .queryParam("sign", sign)
                .build());
        filter.filter(exchange, chain).block();

        verify(chain).filter(any());
    }

    @Test
    void wrongSignatureRejected() {
        long ts = nowSeconds();
        ApiSignFilter filter = new ApiSignFilter(signEnabledProperties(), redisWithSecret(SECRET), new ObjectMapper());
        GatewayFilterChain chain = mock(GatewayFilterChain.class);

        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest
                .get("/api/signed/path")
                .queryParam("appId", APP_ID)
                .queryParam("nonce", "n1")
                .queryParam("timestamp", String.valueOf(ts))
                .queryParam("sign", "WRONG-SIGN")
                .build());
        filter.filter(exchange, chain).block();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(exchange.getResponse().getBodyAsString().block()).contains("SIGNATURE_INVALID");
        verify(chain, never()).filter(any());
    }

    @Test
    void timestampOutOfRangeRejected() {
        long staleTs = nowSeconds() - 3600; // 偏差 1 小时 > expireTimeSeconds(300)
        ApiSignFilter filter = new ApiSignFilter(signEnabledProperties(), redisWithSecret(SECRET), new ObjectMapper());
        GatewayFilterChain chain = mock(GatewayFilterChain.class);

        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest
                .get("/api/signed/path")
                .queryParam("appId", APP_ID)
                .queryParam("nonce", "n1")
                .queryParam("timestamp", String.valueOf(staleTs))
                .queryParam("sign", "ANY")
                .build());
        filter.filter(exchange, chain).block();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(exchange.getResponse().getBodyAsString().block()).contains("SIGNATURE_INVALID");
        verify(chain, never()).filter(any());
    }

    @Test
    void nonceReplayRejected() {
        long ts = nowSeconds();
        Map<String, Object> params = Map.of("appId", APP_ID, "nonce", "n1", "timestamp", String.valueOf(ts));
        String sign = SignUtils.calculateSign(params, SECRET);

        ReactiveStringRedisTemplate redis = redisWithSecret(SECRET);
        // nonce 已存在：setIfAbsent 返回 false → 重放
        when(redis.opsForValue().setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(Mono.just(false));
        ApiSignFilter filter = new ApiSignFilter(signEnabledProperties(), redis, new ObjectMapper());
        GatewayFilterChain chain = mock(GatewayFilterChain.class);

        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest
                .get("/api/signed/path")
                .queryParam("appId", APP_ID)
                .queryParam("nonce", "n1")
                .queryParam("timestamp", String.valueOf(ts))
                .queryParam("sign", sign)
                .build());
        filter.filter(exchange, chain).block();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(exchange.getResponse().getBodyAsString().block()).contains("SIGNATURE_INVALID");
        verify(chain, never()).filter(any());
    }

    @Test
    void complexJsonBodyRejected() {
        long ts = nowSeconds();
        ApiSignFilter filter = new ApiSignFilter(signEnabledProperties(), redisWithSecret(SECRET), new ObjectMapper());
        GatewayFilterChain chain = mock(GatewayFilterChain.class);

        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest
                .post("/api/signed/path")
                .contentType(MediaType.APPLICATION_JSON)
                .queryParam("appId", APP_ID)
                .queryParam("nonce", "n1")
                .queryParam("timestamp", String.valueOf(ts))
                .queryParam("sign", "ANY")
                .body("{\"appId\":\"app1\",\"nested\":{\"a\":1}}"));
        filter.filter(exchange, chain).block();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(exchange.getResponse().getBodyAsString().block()).contains("SIGNATURE_INVALID");
        verify(chain, never()).filter(any());
    }

    @Test
    void bodyTooLargeRejectedWith413() {
        long ts = nowSeconds();
        ApiSignFilter filter = new ApiSignFilter(signEnabledProperties(), redisWithSecret(SECRET), new ObjectMapper());
        GatewayFilterChain chain = mock(GatewayFilterChain.class);

        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest
                .post("/api/signed/path")
                .contentType(MediaType.APPLICATION_JSON)
                .header("Content-Length", "2097152") // 2MB > maxBodyBytes(1MB)
                .queryParam("appId", APP_ID)
                .queryParam("nonce", "n1")
                .queryParam("timestamp", String.valueOf(ts))
                .queryParam("sign", "ANY")
                .build());
        filter.filter(exchange, chain).block();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.PAYLOAD_TOO_LARGE);
        assertThat(exchange.getResponse().getBodyAsString().block()).contains("SIGNED_BODY_TOO_LARGE");
        verify(chain, never()).filter(any());
    }
}
