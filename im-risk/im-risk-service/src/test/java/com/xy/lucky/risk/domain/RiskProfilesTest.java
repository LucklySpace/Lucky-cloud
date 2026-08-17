package com.xy.lucky.risk.domain;

import com.xy.lucky.rpc.api.risk.dto.RiskSubject;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class RiskProfilesTest {

    @Test
    void missingOptionalSubjectFieldsMustNotBreakImmutableMaps() {
        RiskProfiles profiles = new RiskProfiles(
                Map.of(1L, new RiskProfile(35, List.of("ACCOUNT_RISK"))),
                Map.of(), Map.of(), Map.of());

        RiskProfiles.Match match = profiles.match(new RiskSubject(1L, null, null, null, null));

        assertThat(match.score()).isEqualTo(35);
        assertThat(match.tags()).containsExactly("ACCOUNT_RISK");
    }
}
