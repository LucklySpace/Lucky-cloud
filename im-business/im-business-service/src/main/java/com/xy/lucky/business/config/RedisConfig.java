package com.xy.lucky.business.config;

import com.xy.lucky.redis.RedisSerializationFactory;
import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.redisson.config.SingleServerConfig;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.ReactiveRedisConnectionFactory;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.ReactiveRedisTemplate;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.data.redis.serializer.StringRedisSerializer;
import org.springframework.util.StringUtils;

/**
 * Business 专属 Redis 配置
 *
 * <p>标准 {@link org.springframework.data.redis.core.RedisTemplate}、{@link org.springframework.data.redis.core.StringRedisTemplate}
 * 和 {@link org.springframework.data.redis.cache.RedisCacheConfiguration} 由 {@code im-starter-redis}
 * 自动配置提供，此处仅保留 Business 模块需要的：
 * <ul>
 *   <li>{@link RedissonClient} — 分布式锁</li>
 *   <li>{@link ReactiveRedisTemplate} — 响应式操作</li>
 *   <li>{@link RedisMessageListenerContainer} — Redis 消息监听（群组禁言过期等）</li>
 * </ul>
 */
@Configuration
public class RedisConfig {

    @Value("${spring.data.redis.redisson.address}")
    private String address;

    @Value("${spring.data.redis.password}")
    private String password;

    /**
     * Redisson 客户端 — 分布式锁
     *
     * @return {@link RedissonClient}
     */
    @Bean(destroyMethod = "shutdown")
    public RedissonClient redisson() {
        Config config = new Config();
        SingleServerConfig singleServer = config.useSingleServer()
                .setAddress(address)
                .setDatabase(0)
                .setTimeout(3000);

        if (StringUtils.hasText(password)) {
            singleServer.setPassword(password);
        }

        return Redisson.create(config);
    }

    /**
     * 响应式 RedisTemplate — 使用与全局一致的 JSON 序列化器
     *
     * @param factory 响应式 Redis 连接工厂
     * @return {@link ReactiveRedisTemplate}
     */
    @Bean
    public ReactiveRedisTemplate<String, Object> reactiveRedisTemplate(ReactiveRedisConnectionFactory factory) {
        StringRedisSerializer keySerializer = new StringRedisSerializer();

        RedisSerializationContext<String, Object> context = RedisSerializationContext
                .<String, Object>newSerializationContext(keySerializer)
                .value(RedisSerializationFactory.valueSerializer())
                .hashKey(keySerializer)
                .hashValue(RedisSerializationFactory.valueSerializer())
                .build();

        return new ReactiveRedisTemplate<>(factory, context);
    }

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
