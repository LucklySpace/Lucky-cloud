package com.xy.lucky.security.config;

import com.xy.lucky.security.filter.TokenAuthenticationFilter;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.security.web.SecurityFilterChain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class ImSecurityAutoConfigurationTest {

    @Test
    void importsFilterAndKeepsUserSecurityChain() {
        new WebApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(ImSecurityAutoConfiguration.class))
                .withUserConfiguration(UserSecurityConfiguration.class)
                .run(context -> {
                    assertThat(context).hasSingleBean(TokenAuthenticationFilter.class);
                    assertThat(context).hasSingleBean(SecurityFilterChain.class);
                    assertThat(context.getBean(SecurityFilterChain.class))
                            .isSameAs(context.getBean("userSecurityFilterChain"));
                });
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class UserSecurityConfiguration {

        @Bean
        SecurityFilterChain userSecurityFilterChain() {
            return mock(SecurityFilterChain.class);
        }
    }
}
