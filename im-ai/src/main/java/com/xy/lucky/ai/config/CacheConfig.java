package com.xy.lucky.ai.config;

import com.xy.lucky.redis.RedisSerializationFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.serializer.RedisSerializationContext;

import java.time.Duration;

/**
 * AI 模块缓存配置
 *
 * <p>覆盖 im-starter-redis 默认的 {@link RedisCacheConfiguration}，
 * 将 TTL 从 1 天缩短为 60 分钟（AI 对话上下文缓存需要更短过期时间）。
 * 序列化器统一委托给 {@link RedisSerializationFactory}。
 */
@Configuration
public class CacheConfig {

    @Bean
    public RedisCacheConfiguration redisCacheConfiguration() {
        return RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(Duration.ofMinutes(60))
                .disableCachingNullValues()
                .serializeValuesWith(RedisSerializationContext.SerializationPair
                        .fromSerializer(RedisSerializationFactory.valueSerializer()));
    }
}
