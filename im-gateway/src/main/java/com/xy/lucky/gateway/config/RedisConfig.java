package com.xy.lucky.gateway.config;

import com.xy.lucky.redis.RedisSerializationFactory;
import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.ReactiveRedisConnectionFactory;
import org.springframework.data.redis.core.ReactiveRedisTemplate;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.data.redis.serializer.StringRedisSerializer;
import org.springframework.util.StringUtils;

/**
 * Gateway 专属 Redis 配置
 *
 * <p>标准 {@link org.springframework.data.redis.core.RedisTemplate}、{@link org.springframework.data.redis.core.StringRedisTemplate}
 * 和 {@link org.springframework.data.redis.cache.RedisCacheConfiguration} 由 {@code im-starter-redis}
 * 自动配置提供，此处仅保留 Gateway 需要的：
 * <ul>
 *   <li>{@link ReactiveRedisTemplate} — 响应式操作（WebFlux 网关需要）</li>
 *   <li>{@link RedissonClient} — 分布式锁与布隆过滤器</li>
 * </ul>
 */
@Configuration
public class RedisConfig {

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
     * Redisson 客户端 — 分布式锁、布隆过滤器
     *
     * @param address Redisson 地址（spring.data.redis.redisson.address）
     * @param username Redis 用户名
     * @param password Redis 密码
     * @return {@link RedissonClient}
     */
    @Bean(destroyMethod = "shutdown")
    public RedissonClient redissonClient(
            @Value("${spring.data.redis.redisson.address:}") String address,
            @Value("${spring.data.redis.host:127.0.0.1}") String host,
            @Value("${spring.data.redis.port:6379}") int port,
            @Value("${spring.data.redis.username:}") String username,
            @Value("${spring.data.redis.password:}") String password) {
        if (!StringUtils.hasText(address)) {
            address = "redis://" + host + ":" + port;
        }

        Config config = new Config();
        config.useSingleServer().setAddress(address);
        if (StringUtils.hasText(username)) {
            config.useSingleServer().setUsername(username);
        }
        if (StringUtils.hasText(password)) {
            config.useSingleServer().setPassword(password);
        }
        return Redisson.create(config);
    }
}
