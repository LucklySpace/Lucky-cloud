package com.xy.lucky.redisson;

import org.redisson.config.Config;
import org.redisson.spring.starter.RedissonAutoConfigurationCustomizer;
import org.redisson.spring.starter.RedissonAutoConfigurationV4;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;

/**
 * Redisson 与 Spring Data Redis 的配置兼容层。
 */
@AutoConfiguration(before = RedissonAutoConfigurationV4.class)
@ConditionalOnClass({Config.class, RedissonAutoConfigurationV4.class})
public class LuckyRedissonAutoConfiguration {

    /**
     * Spring 属性占位符经常把未配置的 username/password 绑定为空字符串；Spring Data Redis
     * 将其视为未配置，而 Redisson 4.6.1 会原样执行 AUTH，导致空用户名触发 WRONGPASS。
     */
    @Bean
    @Order(Ordered.HIGHEST_PRECEDENCE)
    public RedissonAutoConfigurationCustomizer redissonCredentialNormalizer() {
        return config -> {
            if (config.getUsername() != null && config.getUsername().isBlank()) {
                config.setUsername(null);
            }
            if (config.getPassword() != null && config.getPassword().isEmpty()) {
                config.setPassword(null);
            }
        };
    }
}
