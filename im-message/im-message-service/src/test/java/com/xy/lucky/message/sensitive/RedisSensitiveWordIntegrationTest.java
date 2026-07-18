package com.xy.lucky.message.sensitive;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xy.lucky.sensitive.SensitiveWordProperties;
import com.xy.lucky.sensitive.support.DfaSensitiveWordFilter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.data.redis.connection.RedisPassword;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.UUID;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RedisSensitiveWordIntegrationTest {

    @Test
    @EnabledIfEnvironmentVariable(named = "RUN_REDIS_IT", matches = "true")
    void structuredRulesRoundTripThroughRealRedis() {
        RedisStandaloneConfiguration redisConfig = new RedisStandaloneConfiguration("127.0.0.1", 6379);
        redisConfig.setPassword(RedisPassword.of("lucky"));
        LettuceConnectionFactory connectionFactory = new LettuceConnectionFactory(redisConfig);
        connectionFactory.afterPropertiesSet();
        connectionFactory.start();
        StringRedisTemplate redis = new StringRedisTemplate(connectionFactory);
        redis.afterPropertiesSet();
        String key = "im:sensitive:test:" + UUID.randomUUID();
        String hitWord = "integration-hit-" + UUID.randomUUID();
        try {
            redis.opsForSet().add(key,
                    "{\"word\":\"广告词\",\"matchType\":1,\"replaceWord\":\"[广告]\"}",
                    "{\"word\":\"敏感词\",\"matchType\":2,\"replaceWord\":null}");
            DfaSensitiveWordFilter filter = new DfaSensitiveWordFilter(
                    new RedisSetSensitiveWordProvider(redis, new ObjectMapper(), key),
                    new SensitiveWordProperties());
            filter.afterPropertiesSet();

            assertThat(filter.filter("这是广告词")).isEqualTo("这是[广告]");
            assertThat(filter.contains("广-告词")).isFalse();
            assertThat(filter.contains("敏-感 词")).isTrue();

            SensitiveWordHitRecorder recorder = new SensitiveWordHitRecorder(redis);
            recorder.record(List.of(hitWord, hitWord));
            recorder.flush();
            assertThat(redis.opsForHash().get(SensitiveWordHitRecorder.HIT_COUNT_KEY, hitWord))
                    .isEqualTo("2");
        } finally {
            redis.delete(key);
            redis.opsForHash().delete(SensitiveWordHitRecorder.HIT_COUNT_KEY, hitWord);
            connectionFactory.destroy();
        }
    }
}
