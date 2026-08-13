package com.xy.lucky.oss.client;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class OssAutoConfigurationContractTest {

    @Test
    void backsOffWhenNoProviderIsConfigured() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(OssAutoConfiguration.class))
                .run(context -> assertThat(context).doesNotHaveBean(OssTemplate.class));
    }
}
