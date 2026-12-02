package com.xy.lucky.auth.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * yml 中 {@code trusted-proxies} 以逗号串（含 env 占位默认值形态）或 YAML 列表书写都应绑定成 List。
 */
class TrustedProxyPropertiesTest {

    @Test
    void bindsCommaDelimitedAndListForms() {
        TrustedProxyProperties comma = new Binder(new MapConfigurationPropertySource(
                Map.of("lucky.im.auth.trusted-proxies", "127.0.0.1/8, 10.0.0.0/8")))
                .bind("lucky.im.auth", TrustedProxyProperties.class).get();
        assertThat(comma.getTrustedProxies()).containsExactly("127.0.0.1/8", "10.0.0.0/8");

        TrustedProxyProperties list = new Binder(new MapConfigurationPropertySource(
                Map.of("lucky.im.auth.trusted-proxies[0]", "192.168.0.0/16")))
                .bind("lucky.im.auth", TrustedProxyProperties.class).get();
        assertThat(list.getTrustedProxies()).containsExactly("192.168.0.0/16");

        // 未配置：空列表 = 不信任任何转发头
        TrustedProxyProperties empty = new Binder(new MapConfigurationPropertySource(
                Map.of("lucky.im.auth.trusted-proxies", "")))
                .bind("lucky.im.auth", TrustedProxyProperties.class).get();
        assertThat(empty.getTrustedProxies()).isEmpty();
    }
}
