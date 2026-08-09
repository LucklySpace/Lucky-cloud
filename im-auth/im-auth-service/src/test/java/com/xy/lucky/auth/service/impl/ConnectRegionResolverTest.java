package com.xy.lucky.auth.service.impl;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

class ConnectRegionResolverTest {

    private final ConnectRegionResolver resolver =
            new ConnectRegionResolver("ap-sg", "SG=ap-sg,JP=ap-jp,US=us");

    @Test
    void resolvesTrustedCountryHeaderCaseInsensitively() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("CF-IPCountry", "jp");
        assertThat(resolver.resolve(request)).isEqualTo("ap-jp");
    }

    @Test
    void unknownOrMissingCountryFallsBackToDefaultRegion() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("CF-IPCountry", "XX");
        assertThat(resolver.resolve(request)).isEqualTo("ap-sg");
        assertThat(resolver.resolve(new MockHttpServletRequest())).isEqualTo("ap-sg");
    }
}
