package com.xy.lucky.core.utils;

import org.junit.jupiter.api.Test;

import java.time.temporal.ChronoUnit;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtUtilTest {

    @Test
    void tokenLifecycleShouldExposeUsernameVersionAndRemainingTtl() {
        String token = JwtUtil.createToken("u100", 7L, 5, ChronoUnit.MINUTES);

        assertThat(JwtUtil.validate(token)).isTrue();
        assertThat(JwtUtil.validateAccessToken(token)).isTrue();
        assertThat(JwtUtil.validateRefreshToken(token)).isFalse();
        assertThat(JwtUtil.getTokenUse(token)).isEqualTo(JwtUtil.TOKEN_USE_ACCESS);
        assertThat(JwtUtil.getUsername(token)).isEqualTo("u100");
        assertThat(JwtUtil.getTokenVersion(token)).isEqualTo(7L);
        assertThat(JwtUtil.getRemaining(token, TimeUnit.SECONDS)).isPositive();
    }

    @Test
    void accessAndRefreshTokensMustNotBeInterchangeable() {
        String access = JwtUtil.createAccessToken("u100", 1L, 5, ChronoUnit.MINUTES);
        String refresh = JwtUtil.createRefreshToken("u100", 1L, 1, ChronoUnit.HOURS);

        assertThat(JwtUtil.validateAccessToken(access)).isTrue();
        assertThat(JwtUtil.validateRefreshToken(access)).isFalse();
        assertThat(JwtUtil.validateRefreshToken(refresh)).isTrue();
        assertThat(JwtUtil.validateAccessToken(refresh)).isFalse();
    }

    @Test
    void invalidTokenShouldFailClosed() {
        assertThat(JwtUtil.validate(null)).isFalse();
        assertThat(JwtUtil.validate("not-a-jwt")).isFalse();
        assertThat(JwtUtil.getUsername("not-a-jwt")).isNull();
        assertThat(JwtUtil.getTokenVersion("not-a-jwt")).isZero();
    }

    @Test
    void createTokenShouldRejectInvalidTtl() {
        assertThatThrownBy(() -> JwtUtil.createToken("u100", 1L, 0, ChronoUnit.MINUTES))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("amount");
    }
}
