package com.xy.lucky.connect.utils;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MachineCodeUtilsTest {

    @Test
    void generatedIdIsStableWithinProcess() {
        String first = MachineCodeUtils.getMachineCode();
        assertThat(first)
                .isEqualTo(MachineCodeUtils.getMachineCode())
                .matches("[A-Za-z0-9][A-Za-z0-9._-]*")
                .hasSizeLessThanOrEqualTo(64);
    }

    @Test
    void explicitIdIsTrimmedAndPreserved() {
        assertThat(MachineCodeUtils.resolveBrokerId("  connect-node_01  "))
                .isEqualTo("connect-node_01");
    }

    @Test
    void invalidExplicitIdFailsFast() {
        assertThatThrownBy(() -> MachineCodeUtils.resolveBrokerId("node/01"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining(MachineCodeUtils.BROKER_ID_ENV);
    }
}
