package com.xy.lucky.leaf.config;

import com.xy.lucky.redis.RedisSerializationFactory;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.data.redis.serializer.RedisSerializer;
import org.springframework.data.redis.serializer.StringRedisSerializer;
import org.springframework.stereotype.Component;

/**
 * Leaf 专属 Redis 序列化上下文
 *
 * <p>实现 {@link RedisSerializationContext} 以支持 {@link org.springframework.data.redis.core.ReactiveRedisTemplate}。
 * 序列化器统一委托给 {@link RedisSerializationFactory}，确保与全项目其他模块一致。
 */
@Component
public class MyRedisSerializationContext implements RedisSerializationContext<String, Object> {

    private static final StringRedisSerializer STRING_SERIALIZER = new StringRedisSerializer();
    private static final RedisSerializer<Object> VALUE_SERIALIZER = RedisSerializationFactory.valueSerializer();

    @Override
    public SerializationPair<String> getKeySerializationPair() {
        return SerializationPair.fromSerializer(STRING_SERIALIZER);
    }

    @Override
    public SerializationPair<Object> getValueSerializationPair() {
        return SerializationPair.fromSerializer(VALUE_SERIALIZER);
    }

    @Override
    public SerializationPair<String> getHashKeySerializationPair() {
        return SerializationPair.fromSerializer(STRING_SERIALIZER);
    }

    @Override
    public SerializationPair<Object> getHashValueSerializationPair() {
        return SerializationPair.fromSerializer(VALUE_SERIALIZER);
    }

    @Override
    public SerializationPair<String> getStringSerializationPair() {
        return SerializationPair.fromSerializer(STRING_SERIALIZER);
    }
}
