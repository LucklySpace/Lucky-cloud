package com.xy.lucky.redis;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.annotation.PropertyAccessor;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.DefaultTyping;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.jsontype.BasicPolymorphicTypeValidator;
import tools.jackson.databind.jsontype.PolymorphicTypeValidator;
import org.springframework.data.redis.serializer.GenericJacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.data.redis.serializer.RedisSerializer;
import org.springframework.data.redis.serializer.StringRedisSerializer;

/**
 * Redis 序列化工厂 — 全项目唯一的序列化配置入口
 *
 * <p>所有模块共享同一份 {@link ObjectMapper} 和 {@link RedisSerializer} 配置，
 * 确保跨服务 Redis 缓存兼容。核心决策：
 * <ul>
 *   <li>使用 Jackson 3 原生 {@code GenericJacksonJsonRedisSerializer}，
 *       因为前者内置 {@code @class} 类型元数据，反序列化时无需指定目标类型</li>
 *   <li>启用受限的 {@code DefaultTyping.NON_FINAL_AND_RECORDS}，兼顾多态缓存与反序列化安全</li>
 *   <li>Jackson 3 已原生集成 Java Time、JDK 8 与构造器参数支持，不再注册旧扩展模块</li>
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
            new GenericJacksonJsonRedisSerializer(REDIS_OBJECT_MAPPER);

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
     * @return 配置好的 {@link GenericJacksonJsonRedisSerializer}
     */
    public static RedisSerializer<Object> valueSerializer() {
        return VALUE_SERIALIZER;
    }

    /** Reactive Redis 与阻塞式 RedisTemplate 共享完全相同的线格式。 */
    public static RedisSerializationContext<String, Object> reactiveSerializationContext() {
        StringRedisSerializer keySerializer = new StringRedisSerializer();
        return RedisSerializationContext.<String, Object>newSerializationContext(keySerializer)
                .value(VALUE_SERIALIZER)
                .hashKey(keySerializer)
                .hashValue(VALUE_SERIALIZER)
                .build();
    }

    private static ObjectMapper createRedisObjectMapper() {
        return JsonMapper.builder()
                .changeDefaultPropertyInclusion(ignored ->
                        JsonInclude.Value.construct(JsonInclude.Include.ALWAYS, JsonInclude.Include.ALWAYS))
                .changeDefaultVisibility(visibility ->
                        visibility.withVisibility(PropertyAccessor.ALL, JsonAutoDetect.Visibility.ANY))
                .disable(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
                .disable(SerializationFeature.FAIL_ON_EMPTY_BEANS)
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .activateDefaultTyping(
                        POLYMORPHIC_TYPE_VALIDATOR,
                        DefaultTyping.NON_FINAL_AND_RECORDS,
                        JsonTypeInfo.As.PROPERTY)
                .build();
    }
}
