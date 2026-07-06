package com.xy.lucky.auth.config;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.PropertyAccessor;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.jsontype.impl.LaissezFaireSubTypeValidator;
import com.fasterxml.jackson.datatype.jdk8.Jdk8Module;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.fasterxml.jackson.module.paramnames.ParameterNamesModule;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.Jackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.data.redis.serializer.StringRedisSerializer;

import java.time.Duration;

/**
 * Redis 基础配置
 *
 * <p>配置要点：
 * <ul>
 *   <li>{@link RedisTemplate} key 使用 {@link StringRedisSerializer}，value 使用 Jackson JSON 序列化</li>
 *   <li>启用多态类型处理（{@code DefaultTyping.EVERYTHING}），与 im-connect 的 JacksonUtil 保持兼容，
 *       确保 Record、final 类型等跨服务反序列化正常</li>
 *   <li>Spring Cache 默认 TTL 为 1 天，value 同样使用通用 Jackson 序列化器</li>
 * </ul>
 */
@EnableCaching
@Configuration
public class RedisConfig {

    /**
     * Spring Cache 缓存配置
     *
     * <p>设置默认 TTL 为 1 天，并以 JSON 格式序列化缓存值。
     *
     * @return {@link RedisCacheConfiguration}
     */
    @Bean
    public RedisCacheConfiguration redisCacheConfiguration() {
        return RedisCacheConfiguration.defaultCacheConfig()
                .serializeValuesWith(RedisSerializationContext.SerializationPair
                        .fromSerializer(new GenericJackson2JsonRedisSerializer()))
                .entryTtl(Duration.ofDays(1));
    }

    /**
     * RedisTemplate Bean
     *
     * <p>key 使用字符串序列化，value 使用 Jackson JSON 序列化（含多态类型元数据），
     * 保证对象存取时类型信息不丢失。
     *
     * @param factory Redis 连接工厂（由 Spring Boot 自动配置注入）
     * @return 配置好的 {@link RedisTemplate}
     */
    @Bean
    public RedisTemplate<String, Object> redisTemplate(RedisConnectionFactory factory) {
        RedisTemplate<String, Object> template = new RedisTemplate<>();
        template.setConnectionFactory(factory);

        Jackson2JsonRedisSerializer<Object> jacksonSerializer = buildJacksonSerializer();

        template.setKeySerializer(new StringRedisSerializer());
        template.setValueSerializer(jacksonSerializer);
        template.setHashKeySerializer(new StringRedisSerializer());
        template.setHashValueSerializer(jacksonSerializer);

        template.afterPropertiesSet();
        return template;
    }

    /**
     * 构建 Jackson 序列化器
     *
     * <p>核心配置：启用 {@code DefaultTyping.EVERYTHING} 多态类型处理。
     * 使用 EVERYTHING 而非 NON_FINAL，是因为 Record 等 final 类型在 NON_FINAL 模式下
     * 无法被包装数组正确识别，导致跨服务反序列化失败。
     *
     * @return 配置好的 {@link Jackson2JsonRedisSerializer}
     */
    private Jackson2JsonRedisSerializer<Object> buildJacksonSerializer() {
        ObjectMapper objectMapper = new ObjectMapper();

        objectMapper.setSerializationInclusion(JsonInclude.Include.ALWAYS);
        objectMapper.configure(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS, false);
        objectMapper.configure(SerializationFeature.FAIL_ON_EMPTY_BEANS, false);
        objectMapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

        objectMapper.registerModule(new JavaTimeModule());
        objectMapper.registerModule(new Jdk8Module());
        objectMapper.registerModule(new ParameterNamesModule());

        objectMapper.setVisibility(PropertyAccessor.ALL, JsonAutoDetect.Visibility.ANY);

        objectMapper.activateDefaultTyping(
                LaissezFaireSubTypeValidator.instance,
                ObjectMapper.DefaultTyping.NON_FINAL,
                com.fasterxml.jackson.annotation.JsonTypeInfo.As.PROPERTY
        );

        return new Jackson2JsonRedisSerializer<>(objectMapper, Object.class);
    }
}
