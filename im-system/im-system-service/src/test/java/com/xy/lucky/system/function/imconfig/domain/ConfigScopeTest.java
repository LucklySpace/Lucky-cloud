package com.xy.lucky.system.function.imconfig.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ConfigScopeTest {

    @Test
    void clientVisibleOnlyForClientAndBoth() {
        assertThat(ConfigScope.SERVER.clientVisible()).isFalse();
        assertThat(ConfigScope.CLIENT.clientVisible()).isTrue();
        assertThat(ConfigScope.BOTH.clientVisible()).isTrue();
    }

    @Test
    void parseIsLenientAndFailsClosedToServer() {
        assertThat(ConfigScope.parse("CLIENT")).isEqualTo(ConfigScope.CLIENT);
        assertThat(ConfigScope.parse("both")).isEqualTo(ConfigScope.BOTH); // 大小写无关
        assertThat(ConfigScope.parse("  SERVER ")).isEqualTo(ConfigScope.SERVER);
        // 脏值/空 一律回退 SERVER：永不因坏数据把密钥误暴露给客户端
        assertThat(ConfigScope.parse(null)).isEqualTo(ConfigScope.SERVER);
        assertThat(ConfigScope.parse("")).isEqualTo(ConfigScope.SERVER);
        assertThat(ConfigScope.parse("PUBLIC")).isEqualTo(ConfigScope.SERVER);
    }
}
