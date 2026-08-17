package com.xy.lucky.auth.utils;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.RedisOperations;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.SessionCallback;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Redis 缓存操作工具类
 *
 * <p>对 {@link RedisTemplate} 常用操作进行轻量封装，统一异常处理和日志记录。
 * 用途包括：存在性、缓存读写，以及 OAuth2 授权码等一次性键的原子读取删除。
 */
@Slf4j
@Component
@RequiredArgsConstructor
@SuppressWarnings({"unchecked", "rawtypes"})
public final class RedisCache {

    private final RedisTemplate redisTemplate;

    /**
     * 判断键是否存在
     *
     * @param key Redis 键
     * @return 键存在返回 true，不存在或异常返回 false
     */
    public boolean hasKey(String key) {
        try {
            return redisTemplate.hasKey(key);
        } catch (Exception e) {
            log.error("Redis hasKey 失败: key={}", key, e);
            return false;
        }
    }

    /**
     * 判断 Hash 字段是否存在（HEXISTS）。用于路由表迁到 Hash 分桶后的在线判定。
     *
     * @param key   Hash 键
     * @param field 字段
     * @return 存在返回 true，不存在或异常返回 false
     */
    public boolean hExists(String key, String field) {
        try {
            return Boolean.TRUE.equals(redisTemplate.opsForHash().hasKey(key, field));
        } catch (Exception e) {
            log.error("Redis hExists 失败: key={}, field={}", key, field, e);
            return false;
        }
    }

    /**
     * 获取键对应的值
     *
     * @param key Redis 键
     * @param <T> 值类型
     * @return 对应的值，键不存在时返回 null
     */
    public <T> T get(String key) {
        return (T) redisTemplate.opsForValue().get(key);
    }

    /**
     * 在事务中原子执行 GET 后 DELETE，常用于授权码了一次性消费。
     *
     * <p>键不存在时返回 {@code null}；并发场景下只有一个调用方能取到值。
     */
    @SuppressWarnings("unchecked")
    public <T> T take(String key) {
        try {
            return (T) redisTemplate.execute(new SessionCallback<T>() {
                @Override
                public T execute(RedisOperations operations) throws DataAccessException {
                    operations.multi();
                    operations.opsForValue().get(key);
                    operations.delete(key);
                    List<Object> results = operations.exec();
                    if (results == null || results.isEmpty()) {
                        return null;
                    }
                    return (T) results.getFirst();
                }
            });
        } catch (Exception e) {
            log.error("Redis take 失败: key={}", key, e);
            return null;
        }
    }

    /**
     * 存储键值对并设置过期时间
     *
     * <p>当 {@code time <= 0} 时退化为不设置过期时间的永久存储。
     *
     * @param key      Redis 键
     * @param value    待存储的值（需可序列化）
     * @param time     过期时长
     * @param timeUnit 时间单位
     * @param <T>      值类型
     * @return 存储成功返回 true，异常时返回 false
     */
    public <T> boolean set(String key, T value, long time, TimeUnit timeUnit) {
        try {
            if (time > 0) {
                redisTemplate.opsForValue().set(key, value, time, timeUnit);
            } else {
                redisTemplate.opsForValue().set(key, value);
            }
            return true;
        } catch (Exception e) {
            log.error("Redis set 失败: key={}, time={}, unit={}", key, time, timeUnit, e);
            return false;
        }
    }

    public <T> boolean setIfAbsent(String key, T value, long time, TimeUnit timeUnit) {
        try {
            Boolean success;
            if (time > 0) {
                success = redisTemplate.opsForValue().setIfAbsent(key, value, time, timeUnit);
            } else {
                success = redisTemplate.opsForValue().setIfAbsent(key, value);
            }
            return Boolean.TRUE.equals(success);
        } catch (Exception e) {
            log.error("Redis setIfAbsent 失败: key={}, time={}, unit={}", key, time, timeUnit, e);
            return false;
        }
    }
}
