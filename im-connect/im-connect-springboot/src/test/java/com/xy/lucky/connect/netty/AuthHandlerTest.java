package com.xy.lucky.connect.netty;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AuthHandlerTest {

    @Test
    void tokenCookieCanAppearAfterOtherCookies() {
        assertThat(AuthHandler.extractTokenFromCookieHeader("theme=dark; token=access-token; locale=zh-CN"))
                .isEqualTo("access-token");
    }

    @Test
    void missingTokenCookieReturnsNull() {
        assertThat(AuthHandler.extractTokenFromCookieHeader("theme=dark; locale=zh-CN")).isNull();
        assertThat(AuthHandler.extractTokenFromCookieHeader(null)).isNull();
    }
}
