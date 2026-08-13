package com.xy.lucky.general.version;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PrefixedSemanticApiVersionParserTest {

    private final PrefixedSemanticApiVersionParser parser = new PrefixedSemanticApiVersionParser();

    @Test
    void acceptsConventionalVPrefixWithoutWeakeningSemanticVersioning() {
        assertThat(parser.parseVersion("v1")).isEqualTo(parser.parseVersion("1.0.0"));
        assertThat(parser.parseVersion("V1.2")).isEqualTo(parser.parseVersion("1.2.0"));
    }

    @Test
    void rejectsNonSemanticVersions() {
        assertThatThrownBy(() -> parser.parseVersion("release-1"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
