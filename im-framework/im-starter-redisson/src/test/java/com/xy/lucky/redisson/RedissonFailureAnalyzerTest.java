package com.xy.lucky.redisson;

import org.junit.jupiter.api.Test;
import org.redisson.client.RedisAuthRequiredException;
import org.redisson.client.RedisWrongPasswordException;
import org.springframework.boot.diagnostics.FailureAnalysis;

import java.util.concurrent.ExecutionException;

import static org.assertj.core.api.Assertions.assertThat;

class RedissonFailureAnalyzerTest {

    private final RedissonFailureAnalyzer analyzer = new RedissonFailureAnalyzer();

    @Test
    void explainsRejectedCredentialsWithoutPrintingThem() {
        FailureAnalysis analysis = analyzer.analyze(new ExecutionException(
                new RedisWrongPasswordException("WRONGPASS password masked")));

        assertThat(analysis).isNotNull();
        assertThat(analysis.getDescription()).contains("拒绝");
        assertThat(analysis.getAction())
                .contains("spring.data.redis.username/password")
                .doesNotContain("masked");
    }

    @Test
    void distinguishesMissingAuthentication() {
        FailureAnalysis analysis = analyzer.analyze(new ExecutionException(
                new RedisAuthRequiredException("NOAUTH Authentication required")));

        assertThat(analysis).isNotNull();
        assertThat(analysis.getDescription()).contains("未生效");
        assertThat(analysis.getAction()).contains("SPRING_DATA_REDIS_PASSWORD");
    }
}
