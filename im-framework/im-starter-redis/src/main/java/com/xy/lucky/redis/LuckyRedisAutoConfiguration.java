package com.xy.lucky.redis;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration;
import org.springframework.boot.autoconfigure.cache.CacheAutoConfiguration;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Bean;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.data.redis.serializer.StringRedisSerializer;

import java.time.Duration;

/**
 * Lucky Cloud 统一 Redis 自动配置
 *
 * <p>所有微服务模块只需引入 {@code im-starter-redis} 依赖，即可获得：
 * <ul>
 *   <li>{@link RedisTemplate} — key=String, value=JSON(EVERYTHING typing)</li>
 *   <li>{@link StringRedisTemplate} — 纯字符串操作</li>
 *   <li>{@link RedisCacheConfiguration} — Spring Cache 默认 TTL=1 天</li>
 *   <li>{@code @EnableCaching} — 自动开启缓存注解</li>
 * </ul>
 *
 * <p>本配置在 Spring Boot {@link RedisAutoConfiguration} 之前生效，
 * 因此 Spring Boot 的默认 RedisTemplate/StringRedisTemplate 不会被创建。
 *
 * <p>模块若需额外 Bean（如 {@code ReactiveRedisTemplate}、{@code RedissonClient}），
 * 在模块内定义即可，本类的标准 Bean 通过 {@code @ConditionalOnMissingBean} 不会冲突。
 */
@AutoConfiguration(before = {RedisAutoConfiguration.class, CacheAutoConfiguration.class})
@ConditionalOnClass(RedisTemplate.class)
@EnableCaching
public class LuckyRedisAutoConfiguration {

    /**
     * 统一 RedisTemplate — key=String, value=JSON(含多态类型元数据)
     *
     * @param factory Redis 连接工厂（由 Spring Boot 自动配置注入）
     * @return 配置好的 {@link RedisTemplate}
     */
    @Bean
    @ConditionalOnMissingBean(name = "redisTemplate")
    public RedisTemplate<String, Object> redisTemplate(RedisConnectionFactory factory) {
        RedisTemplate<String, Object> template = new RedisTemplate<>();
        template.setConnectionFactory(factory);

        StringRedisSerializer keySerializer = new StringRedisSerializer();
        template.setKeySerializer(keySerializer);
        template.setHashKeySerializer(keySerializer);

        template.setValueSerializer(RedisSerializationFactory.valueSerializer());
        template.setHashValueSerializer(RedisSerializationFactory.valueSerializer());

        template.afterPropertiesSet();
        return template;
    }

    /**
     * StringRedisTemplate — 纯字符串操作
     *
     * @param factory Redis 连接工厂
     * @return {@link StringRedisTemplate}
     */
    @Bean
    @ConditionalOnMissingBean(StringRedisTemplate.class)
    public StringRedisTemplate stringRedisTemplate(RedisConnectionFactory factory) {
        return new StringRedisTemplate(factory);
    }

    /**
     * Spring Cache 默认配置 — TTL=1 天，value 使用统一 JSON 序列化
     *
     * @return {@link RedisCacheConfiguration}
     */
    @Bean
    @ConditionalOnMissingBean
    public RedisCacheConfiguration redisCacheConfiguration() {
        return RedisCacheConfiguration.defaultCacheConfig()
                .serializeValuesWith(RedisSerializationContext.SerializationPair
                        .fromSerializer(RedisSerializationFactory.valueSerializer()))
                .entryTtl(Duration.ofDays(1));
    }
}
