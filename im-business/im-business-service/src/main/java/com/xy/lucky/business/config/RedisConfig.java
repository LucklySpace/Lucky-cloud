package com.xy.lucky.business.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

/**
 * Business 专属 Redis 配置
 *
 * <p>标准 {@link org.springframework.data.redis.core.RedisTemplate}、{@link org.springframework.data.redis.core.StringRedisTemplate}
 * 和 {@link org.springframework.data.redis.cache.RedisCacheConfiguration} 由 {@code im-starter-redis}
 * 自动配置提供，Redisson 由 {@code im-redisson-spring-boot-starter} 提供；此处只保留业务频道监听容器。
 * <ul>
 *   <li>{@link RedisMessageListenerContainer} — Redis 消息监听（群组禁言过期等）</li>
 * </ul>
 */
@Configuration
public class RedisConfig {

    /**
     * Redis 消息监听容器 — 用于接收频道消息（如禁言过期通知）
     *
     * @param factory Redis 连接工厂
     * @return {@link RedisMessageListenerContainer}
     */
    @Bean
    public RedisMessageListenerContainer redisMessageListenerContainer(RedisConnectionFactory factory) {
        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(factory);
        return container;
    }
}
