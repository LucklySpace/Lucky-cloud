package com.xy.lucky.live.livekit;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LiveKitSecretGuardTest {

    private static final String STRONG = "8f2c1e6a-4d90-47bb-9c7a-strong-random-secret";

    private LiveKitSecretGuard guard() {
        return new LiveKitSecretGuard(new MockEnvironment());
    }

    @Test
    void prodWithPublicOrWeakSecretFailsFast() {
        // 内置 "secret"、application.yml 内置默认值、空白 —— prod 一律拒绝启动
        assertThatThrownBy(() -> guard().check("secret", true))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("拒绝以不安全配置在 prod 启动");
        assertThatThrownBy(() -> guard().check("IqWwfyPWlpprnCKQ58HBLzG-Sf34HJkB", true))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> guard().check("   ", true))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void nonProdWithPublicSecretOnlyWarns() {
        assertThatCode(() -> guard().check("secret", false)).doesNotThrowAnyException();
    }

    @Test
    void strongSecretPassesRegardlessOfProfile() {
        assertThatCode(() -> guard().check(STRONG, true)).doesNotThrowAnyException();
        assertThatCode(() -> guard().check(STRONG, false)).doesNotThrowAnyException();
    }
}
