package com.xy.lucky.message.config;

import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class MessageDevConfigTest {

    @Test
    void devConfigShouldUseDedicatedRedisAndRabbitPasswordVariables() throws IOException {
        Path config = Path.of("..", "..", "deploy", "nacos", "dev", "im-message-dev.yml").normalize();
        Map<String, Object> yaml = new Yaml().load(Files.readString(config));

        Map<?, ?> spring = (Map<?, ?>) yaml.get("spring");
        Map<?, ?> data = (Map<?, ?>) spring.get("data");
        Map<?, ?> redis = (Map<?, ?>) data.get("redis");
        Map<?, ?> rabbit = (Map<?, ?>) spring.get("rabbitmq");

        assertThat(redis.get("password")).isEqualTo("${REDIS_PASSWORD}");
        assertThat(rabbit.get("password")).isEqualTo("${RABBITMQ_DEFAULT_PASS}");
    }
}
