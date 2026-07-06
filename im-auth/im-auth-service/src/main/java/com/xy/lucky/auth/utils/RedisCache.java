package com.xy.lucky.auth.utils;

import jakarta.annotation.Resource;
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
 * 用途包括：TTL、存在性、删除、缓存读写、计数，以及 OAuth2 授权码等一次性键的原子读取删除。
 */
@Slf4j
@Component
@RequiredArgsConstructor
@SuppressWarnings({"unchecked", "rawtypes"})
public final class RedisCache {

    private final RedisTemplate redisTemplate;

    /**
     * 设置键的过期时间（秒）
     *
     * @param key     Redis 键
     * @param seconds 过期时长（秒），必须大于 0
     * @return 设置成功返回 true，异常时返回 false
     */
    public boolean expire(String key, long seconds) {
        try {
            if (seconds > 0) {
                redisTemplate.expire(key, seconds, TimeUnit.SECONDS);
            }
            return true;
        } catch (Exception e) {
            log.error("Redis expire 失败: key={}", key, e);
            return false;
        }
    }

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
     * 删除一个或多个键
     *
     * @param keys 待删除的键，支持多个
     */
    public void del(String... keys) {
        if (keys == null || keys.length == 0) {
            return;
        }
        if (keys.length == 1) {
            redisTemplate.delete(keys[0]);
        } else {
            redisTemplate.delete(List.of(keys));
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

    /**
     * 原子递增并返回递增后的值
     *
     * <p>首次调用会自动创建键，结合 {@link #expire} 可实现滑动窗口计数器。
     *
     * @param key   Redis 键
     * @param delta 递增步长，必须大于 0
     * @return 递增后的值
     */
    public long incr(String key, long delta) {
        if (delta < 0) {
            throw new IllegalArgumentException("递增步长必须大于 0");
        }
        return redisTemplate.opsForValue().increment(key, delta);
    }
}
