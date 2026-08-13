package com.xy.lucky.gray;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GrayRouteDeciderTest {

    @Test
    void explicitLaneWhitelistAndStableRequestAreDeterministic() {
        GrayProperties properties = new GrayProperties();
        properties.setVersion("canary-2026-08");
        properties.setUserWhitelist(List.of("42"));
        GrayRouteDecider decider = new GrayRouteDecider(properties);

        assertThat(decider.decide("true", null)).isEqualTo("canary-2026-08");
        assertThat(decider.decide("lane-b", null)).isEqualTo("lane-b");
        assertThat(decider.decide("false", "42")).isEqualTo("canary-2026-08");
        assertThat(decider.decide(null, "42")).isEqualTo("canary-2026-08");
        assertThat(decider.decide(null, "7")).isNull();
        assertThat(decider.decide(null, null)).isNull();
    }

    @Test
    void invalidPercentageFailsFast() {
        GrayProperties properties = new GrayProperties();
        properties.setPercentage(101);
        assertThatThrownBy(() -> new GrayRouteDecider(properties))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("between 0 and 100");
    }
}
