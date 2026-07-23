package com.xy.lucky.connect.netty.service;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AbstractRemoteServerTest {

    @Test
    void validPortsKeepConfiguredOrder() {
        assertThat(AbstractRemoteServer.validatePorts(List.of(19001, 19000)))
                .containsExactly(19001, 19000);
    }

    @Test
    void emptyInvalidAndDuplicatePortsFailFast() {
        assertThatThrownBy(() -> AbstractRemoteServer.validatePorts(List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> AbstractRemoteServer.validatePorts(List.of(0)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> AbstractRemoteServer.validatePorts(List.of(19000, 19000)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("重复");
    }
}
