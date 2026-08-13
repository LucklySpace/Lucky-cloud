package com.xy.lucky.redisson;

import org.junit.jupiter.api.Test;
import org.redisson.config.Config;
import org.redisson.config.SingleServerConfig;
import org.redisson.spring.starter.RedissonAutoConfigurationCustomizer;
import org.redisson.spring.starter.RedissonAutoConfigurationV4;
import org.redisson.spring.starter.RedissonProperties;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.data.redis.autoconfigure.DataRedisConnectionDetails;
import org.springframework.boot.data.redis.autoconfigure.DataRedisProperties;
import org.springframework.context.support.StaticApplicationContext;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RedissonConfigurationContractTest {

    @Test
    void standardSpringDataRedisPropertiesAreTheSingleConnectionSource() {
        DataRedisProperties redisProperties = new DataRedisProperties();
        redisProperties.setHost("redis.internal");
        redisProperties.setPort(6380);
        redisProperties.setUsername("application");
        redisProperties.setPassword("secret");
        redisProperties.setDatabase(3);
        redisProperties.setConnectTimeout(Duration.ofSeconds(2));
        redisProperties.setTimeout(Duration.ofSeconds(4));

        AtomicReference<Config> captured = captureConfiguration(
                redisProperties, new StaticApplicationContext());
        SingleServerConfig singleServerConfig = ReflectionTestUtils.invokeMethod(
                captured.get(), "getSingleServerConfig");
        assertThat(singleServerConfig).isNotNull();
        assertThat(singleServerConfig.getAddress())
                .isEqualTo("redis://redis.internal:6380");
        assertThat(captured.get().getUsername()).isEqualTo("application");
        assertThat(captured.get().getPassword()).isEqualTo("secret");
        assertThat(singleServerConfig.getDatabase()).isEqualTo(3);
        assertThat(singleServerConfig.getConnectTimeout()).isEqualTo(2_000);
        assertThat(singleServerConfig.getTimeout()).isEqualTo(4_000);
    }

    @Test
    void bootConnectionDetailsOverrideStaticEndpointAndCredentials() {
        DataRedisProperties redisProperties = new DataRedisProperties();
        redisProperties.setHost("stale.redis.internal");
        redisProperties.setPort(6379);
        redisProperties.setUsername("stale-user");
        redisProperties.setPassword("stale-password");
        redisProperties.setDatabase(0);

        DataRedisConnectionDetails connectionDetails = new DataRedisConnectionDetails() {
            @Override
            public String getUsername() {
                return "runtime-user";
            }

            @Override
            public String getPassword() {
                return "runtime-password";
            }

            @Override
            public Standalone getStandalone() {
                return Standalone.of("runtime.redis.internal", 6381, 5);
            }
        };

        StaticApplicationContext applicationContext = new StaticApplicationContext();
        applicationContext.getBeanFactory()
                .registerSingleton("redisConnectionDetails", connectionDetails);

        AtomicReference<Config> captured = captureConfiguration(redisProperties, applicationContext);
        SingleServerConfig singleServerConfig = ReflectionTestUtils.invokeMethod(
                captured.get(), "getSingleServerConfig");

        assertThat(singleServerConfig).isNotNull();
        assertThat(singleServerConfig.getAddress())
                .isEqualTo("redis://runtime.redis.internal:6381");
        assertThat(captured.get().getUsername()).isEqualTo("runtime-user");
        assertThat(captured.get().getPassword()).isEqualTo("runtime-password");
        assertThat(singleServerConfig.getDatabase()).isEqualTo(5);
    }

    @Test
    void advancedRedissonSettingsUseTheOfficialPrefix() {
        ConfigurationProperties annotation = RedissonProperties.class
                .getAnnotation(ConfigurationProperties.class);

        assertThat(annotation).isNotNull();
        assertThat(annotation.prefix()).isEqualTo("spring.redis.redisson");
        assertThat(RedissonProperties.class.getDeclaredFields())
                .extracting("name")
                .containsExactlyInAnyOrder("config", "file");
    }

    @Test
    void emptyBootCredentialsAreNormalizedBeforeRedissonConnects() {
        Config config = new Config()
                .setUsername("")
                .setPassword("");

        new LuckyRedissonAutoConfiguration()
                .redissonCredentialNormalizer()
                .customize(config);

        assertThat(config.getUsername()).isNull();
        assertThat(config.getPassword()).isNull();
    }

    private static AtomicReference<Config> captureConfiguration(
            DataRedisProperties redisProperties,
            StaticApplicationContext applicationContext) {
        AtomicReference<Config> captured = new AtomicReference<>();
        RedissonAutoConfigurationCustomizer captureBeforeConnect = config -> {
            captured.set(config);
            throw new StopBeforeConnectException();
        };

        RedissonAutoConfigurationV4 autoConfiguration = new RedissonAutoConfigurationV4();
        ReflectionTestUtils.setField(autoConfiguration, "redisProperties", redisProperties);
        ReflectionTestUtils.setField(autoConfiguration, "redissonProperties", new RedissonProperties());
        ReflectionTestUtils.setField(autoConfiguration, "redissonAutoConfigurationCustomizers",
                List.of(captureBeforeConnect));
        ReflectionTestUtils.setField(autoConfiguration, "ctx", applicationContext);

        assertThatThrownBy(autoConfiguration::redisson)
                .isInstanceOf(StopBeforeConnectException.class);
        assertThat(captured.get()).isNotNull();
        return captured;
    }

    private static final class StopBeforeConnectException extends RuntimeException {
    }
}
