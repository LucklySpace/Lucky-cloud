package com.xy.lucky.message.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class MessageArchiveConfigurationTest {

    @Test
    void applicationConfigurationKeepsMessageArchiveEnabledByDefault() throws Exception {
        List<PropertySource<?>> sources = new YamlPropertySourceLoader()
                .load("application", new ClassPathResource("application.yml"));

        Object configuredValue = sources.stream()
                .map(source -> source.getProperty("lucky.im.message.archive.enabled"))
                .filter(value -> value != null)
                .findFirst()
                .orElse(null);

        assertThat(configuredValue).isEqualTo("${IM_MESSAGE_ARCHIVE_ENABLED:true}");
        assertThat(new MessageArchiveProperties().isEnabled()).isTrue();
    }
}
