package com.xy.lucky.redisson;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(classes = RedissonSpringDataRedisIT.TestApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.NONE)
@EnabledIfEnvironmentVariable(named = "REDIS_IT_ENABLED", matches = "true")
class RedissonSpringDataRedisIT {

    @Autowired
    private StringRedisTemplate stringRedisTemplate;

    @Autowired
    private RedissonClient redissonClient;

    @DynamicPropertySource
    static void redisProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.host", () -> env("REDIS_IT_HOST", "127.0.0.1"));
        registry.add("spring.data.redis.port", () -> env("REDIS_IT_PORT", "6379"));
        registry.add("spring.data.redis.username", () -> "");
        registry.add("spring.data.redis.password", () -> env("REDIS_IT_PASSWORD", ""));
        registry.add("spring.data.redis.connect-timeout", () -> "2s");
        registry.add("spring.data.redis.timeout", () -> "3s");
    }

    @Test
    void springDataRedisAndRedissonShareTheSameBootConnection() {
        String ping = stringRedisTemplate.execute((RedisCallback<String>) RedisConnection::ping);
        assertThat(ping).isEqualTo("PONG");

        String key = "it:redisson-spring-data:" + UUID.randomUUID();
        try {
            redissonClient.getBucket(key, StringCodec.INSTANCE).set("connected");
            assertThat(stringRedisTemplate.opsForValue().get(key)).isEqualTo("connected");
        } finally {
            stringRedisTemplate.delete(key);
        }
    }

    private static String env(String name, String defaultValue) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? defaultValue : value;
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class TestApplication {
    }
}
