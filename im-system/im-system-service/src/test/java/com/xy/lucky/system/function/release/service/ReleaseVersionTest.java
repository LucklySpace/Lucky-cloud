package com.xy.lucky.system.function.release.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ReleaseVersionTest {
    @Test
    void followsSemanticVersionPrecedence() {
        assertThat(ReleaseVersion.parse("v1.2.0").compareTo(ReleaseVersion.parse("1.1.99"))).isPositive();
        assertThat(ReleaseVersion.parse("1.0.0").compareTo(ReleaseVersion.parse("1.0.0-rc.1"))).isPositive();
        assertThat(ReleaseVersion.parse("1.0.0-rc.10").compareTo(ReleaseVersion.parse("1.0.0-rc.2"))).isPositive();
        assertThat(ReleaseVersion.parse("1.0.0+build.2").compareTo(ReleaseVersion.parse("1.0.0+build.1"))).isZero();
    }

    @Test
    void rejectsMalformedVersions() {
        assertThatThrownBy(() -> ReleaseVersion.parse("latest"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("版本号");
    }
}
