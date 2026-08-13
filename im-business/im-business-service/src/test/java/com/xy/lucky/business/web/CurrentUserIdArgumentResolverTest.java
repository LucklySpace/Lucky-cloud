package com.xy.lucky.business.web;

import com.xy.lucky.core.constants.IMConstant;
import com.xy.lucky.core.utils.JwtUtil;
import com.xy.lucky.general.exception.GlobalException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;

import java.time.temporal.ChronoUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CurrentUserIdArgumentResolverTest {

    private final CurrentUserIdArgumentResolver resolver = new CurrentUserIdArgumentResolver();

    private ServerWebExchange exchangeWith(String headerValue) {
        String accessToken = JwtUtil.createAccessToken("42", 1L, 5, ChronoUnit.MINUTES);
        MockServerHttpRequest.BaseBuilder<?> builder = MockServerHttpRequest.get("/api/x")
                .header(IMConstant.AUTH_TOKEN_HEADER, IMConstant.BEARER_PREFIX + accessToken);
        if (headerValue != null) {
            builder.header(IMConstant.USER_ID_HEADER, headerValue);
        }
        return MockServerWebExchange.from(builder.build());
    }

    @Test
    void resolvesTrustedUserIdFromHeader() {
        Object value = resolver.resolveArgument(null, null, exchangeWith("42")).block();
        assertEquals(42L, value); // 取自可信头，与客户端请求体无关
    }

    @Test
    void missingHeaderFailsClosed() {
        // 缺访问令牌 → 拒绝，绝不回退到请求体 userId
        ServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/api/x").build());
        assertThrows(GlobalException.class, () -> resolver.resolveArgument(null, null, exchange).block());
    }

    @Test
    void nonNumericHeaderFailsClosed() {
        assertThrows(GlobalException.class, () -> resolver.resolveArgument(null, null, exchangeWith("abc")).block());
    }
}
