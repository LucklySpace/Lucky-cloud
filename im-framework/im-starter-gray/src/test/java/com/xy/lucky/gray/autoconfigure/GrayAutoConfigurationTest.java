package com.xy.lucky.gray.autoconfigure;

import com.xy.lucky.gray.GrayRouteDecider;
import com.xy.lucky.gray.gateway.GrayGlobalFilter;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ReactiveWebApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class GrayAutoConfigurationTest {

    private final ReactiveWebApplicationContextRunner contextRunner =
            new ReactiveWebApplicationContextRunner()
                    .withConfiguration(AutoConfigurations.of(GrayAutoConfiguration.class));

    @Test
    void isOptInAndRegistersGatewayComponentsOnlyWhenEnabled() {
        contextRunner.run(context -> assertThat(context)
                .doesNotHaveBean(GrayGlobalFilter.class)
                .doesNotHaveBean(GrayRouteDecider.class));

        contextRunner.withPropertyValues("lucky.im.gray.enabled=true")
                .run(context -> assertThat(context)
                        .hasSingleBean(GrayGlobalFilter.class)
                        .hasSingleBean(GrayRouteDecider.class));
    }
}
