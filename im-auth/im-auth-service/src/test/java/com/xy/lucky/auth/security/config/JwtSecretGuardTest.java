package com.xy.lucky.auth.security.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtSecretGuardTest {

    private JwtSecretGuard guard() {
        return new JwtSecretGuard(new MockEnvironment());
    }

    @Test
    void prodWithDefaultSecretFailsFast() {
        assertThatThrownBy(() -> guard().check(true, true))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("拒绝以不安全配置在 prod 启动");
    }

    @Test
    void nonProdWithDefaultSecretOnlyWarns() {
        // 非 prod 用默认密钥：放行(仅告警)，不抛
        assertThatCode(() -> guard().check(true, false)).doesNotThrowAnyException();
    }

    @Test
    void strongSecretPassesRegardlessOfProfile() {
        assertThatCode(() -> guard().check(false, true)).doesNotThrowAnyException();
        assertThatCode(() -> guard().check(false, false)).doesNotThrowAnyException();
    }
}
