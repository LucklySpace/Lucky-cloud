package com.xy.lucky.live.livekit;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThat;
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
        assertThatThrownBy(() -> guard().check("secret", true, true))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("拒绝以不安全配置在 prod 启动");
        assertThatThrownBy(() -> guard().check("IqWwfyPWlpprnCKQ58HBLzG-Sf34HJkB", true, true))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> guard().check("   ", true, true))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void nonProdWithPublicSecretOnlyWarns() {
        assertThatCode(() -> guard().check("secret", true, false)).doesNotThrowAnyException();
    }

    @Test
    void strongSecretPassesRegardlessOfProfile() {
        assertThatCode(() -> guard().check(STRONG, true, true)).doesNotThrowAnyException();
        assertThatCode(() -> guard().check(STRONG, true, false)).doesNotThrowAnyException();
    }

    @Test
    void srsProviderSkipsGuardEvenWithWeakSecretInProd() {
        // 未启用 LiveKit（provider=srs）→ 该密钥不参与签发，即便 prod+弱密钥也不拦
        assertThatCode(() -> guard().check("secret", false, true)).doesNotThrowAnyException();
    }

    @Test
    void isLiveKitActiveOnlyFalseForExplicitSrs() {
        assertThat(LiveKitSecretGuard.isLiveKitActive("livekit")).isTrue();
        assertThat(LiveKitSecretGuard.isLiveKitActive(null)).isTrue();   // 缺省回退 livekit
        assertThat(LiveKitSecretGuard.isLiveKitActive("")).isTrue();
        assertThat(LiveKitSecretGuard.isLiveKitActive("typo")).isTrue(); // 未知也回退 livekit
        assertThat(LiveKitSecretGuard.isLiveKitActive("srs")).isFalse();
        assertThat(LiveKitSecretGuard.isLiveKitActive(" SRS ")).isFalse();
    }
}
