package com.xy.lucky.security;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SecurityAuthPropertiesTest {

    @Test
    void healthEndpointsRemainPublicWhenApplicationConfigReplacesIgnoreList() {
        SecurityAuthProperties properties = new SecurityAuthProperties();

        properties.setIgnore(new String[]{"/api/v1/auth/login", "/actuator/health"});

        assertThat(properties.getIgnore())
                .containsExactly(
                        "/actuator/health",
                        "/actuator/health/**",
                        "/api/v1/auth/login"
                );
    }

    @Test
    void nullApplicationIgnoreListKeepsHealthEndpointsPublic() {
        SecurityAuthProperties properties = new SecurityAuthProperties();

        properties.setIgnore(null);

        assertThat(properties.getIgnore())
                .containsExactly("/actuator/health", "/actuator/health/**");
    }
}
