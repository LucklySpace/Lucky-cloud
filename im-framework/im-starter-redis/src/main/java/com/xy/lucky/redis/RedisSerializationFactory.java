package com.xy.lucky.redis;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.annotation.PropertyAccessor;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.jsontype.BasicPolymorphicTypeValidator;
import com.fasterxml.jackson.databind.jsontype.PolymorphicTypeValidator;
import com.fasterxml.jackson.datatype.jdk8.Jdk8Module;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.fasterxml.jackson.module.paramnames.ParameterNamesModule;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializer;

/**
 * Redis 序列化工厂 — 全项目唯一的序列化配置入口
 *
 * <p>所有模块共享同一份 {@link ObjectMapper} 和 {@link RedisSerializer} 配置，
 * 确保跨服务 Redis 缓存兼容。核心决策：
 * <ul>
 *   <li>使用 {@code GenericJackson2JsonRedisSerializer}（而非 {@code Jackson2JsonRedisSerializer}），
 *       因为前者内置 {@code @class} 类型元数据，反序列化时无需指定目标类型</li>
 *   <li>启用 {@code DefaultTyping.EVERYTHING}，确保 Record、final 类型等
 *       在序列化时保留完整类型信息，避免跨服务反序列化失败</li>
 *   <li>注册 JavaTime/Jdk8/ParameterNames 模块，支持 JSR-310 时间类型</li>
 * </ul>
 *
 * <p>模块若需自定义 {@link org.springframework.data.redis.core.ReactiveRedisTemplate} 等 Bean，
 * 应调用 {@link #valueSerializer()} 获取统一的序列化器，而非自行创建 ObjectMapper。
 */
public final class RedisSerializationFactory {

    /**
     * 受限的多态类型校验器：仅允许本项目与必要 JDK 基础类型参与多态反序列化，
     * 阻断第三方 gadget 类（Spring/commons-collections/c3p0/xalan 等）被 {@code @class}
     * 指定实例化的 RCE 面。相比 {@code LaissezFaireSubTypeValidator}（放行任意类）安全得多，
     * 且保持 EVERYTHING 的线格式不变（允许的类型序列化结果一致）。
     * <p>新增需要跨服务/入 Redis 的类型时，务必位于 {@code com.xy.lucky} 包下，否则在此显式放行。
     * <p>必须声明在 {@link #REDIS_OBJECT_MAPPER} 之前：后者在类初始化时即调用
     * {@link #createRedisObjectMapper()} 使用本校验器。
     */
    private static final PolymorphicTypeValidator POLYMORPHIC_TYPE_VALIDATOR = BasicPolymorphicTypeValidator.builder()
            .allowIfSubType("com.xy.lucky.")
            // 收窄至缓存 DTO 字段实际会用到的 JDK 子包，而非放行整个 java.*：
            // 集合/UUID/Date、基础包装/String、时间、精确数值。已知反序列化 gadget 均在此范围外。
            .allowIfSubType("java.util.")
            .allowIfSubType("java.lang.")
            .allowIfSubType("java.time.")
            .allowIfSubType("java.math.")
            .allowIfSubTypeIsArray()
            .build();

    private static final ObjectMapper REDIS_OBJECT_MAPPER = createRedisObjectMapper();
    private static final RedisSerializer<Object> VALUE_SERIALIZER =
            new GenericJackson2JsonRedisSerializer(REDIS_OBJECT_MAPPER);

    private RedisSerializationFactory() {
    }

    /**
     * 返回全局共享的 Redis {@link ObjectMapper} 实例。
     *
     * @return 不可变的共享 ObjectMapper
     */
    public static ObjectMapper redisObjectMapper() {
        return REDIS_OBJECT_MAPPER;
    }

    /**
     * 返回全局共享的 Redis value 序列化器。
     *
     * @return 配置好的 {@link GenericJackson2JsonRedisSerializer}
     */
    public static RedisSerializer<Object> valueSerializer() {
        return VALUE_SERIALIZER;
    }

    private static ObjectMapper createRedisObjectMapper() {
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
                POLYMORPHIC_TYPE_VALIDATOR,
                ObjectMapper.DefaultTyping.EVERYTHING,
                JsonTypeInfo.As.PROPERTY
        );

        return objectMapper;
    }
}
