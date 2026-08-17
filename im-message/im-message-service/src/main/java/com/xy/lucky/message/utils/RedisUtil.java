package com.xy.lucky.message.utils;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.RedisOperations;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.SessionCallback;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Redis 通用操作封装。
 * 统一处理常见的参数校验、过期时间保护和空结果兜底，避免业务层重复样板代码。
 */
@Component
@RequiredArgsConstructor
public class RedisUtil {

    private final RedisTemplate<String, Object> redisTemplate;

    /**
     * 获取单个键值。
     *
     * @param key 键
     */
    public Object get(String key) {
        if (!StringUtils.hasText(key)) {
            return null;
        }
        return redisTemplate.opsForValue().get(key);
    }

    /**
     * 批量获取键值。
     * 使用 MGET 一次性拉取，结果顺序与 keys 保持一致。
     * 返回的值经过 RedisTemplate 的 value 反序列化器处理，确保类型正确。
     *
     * @param keys 键集合
     * @return 值列表（顺序与 keys 一致，不存在的键对应 null）
     */
    public List<Object> batchGet(List<String> keys) {
        if (keys == null || keys.isEmpty()) {
            return Collections.emptyList();
        }
        List<Object> results = redisTemplate.opsForValue().multiGet(keys);
        return results != null ? results : Collections.nCopies(keys.size(), null);
    }

    /**
     * 设置键值并指定过期时间
     *
     * @param key           键
     * @param value         值
     * @param expireSeconds 过期时间（秒）
     */
    public void set(String key, Object value, long expireSeconds) {
        if (!StringUtils.hasText(key)) {
            return;
        }
        long ttl = Math.max(1L, expireSeconds);
        redisTemplate.opsForValue().set(key, value, Duration.ofSeconds(ttl));
    }

    /**
     * 删除键
     *
     * @param key 键
     */
    public void del(String key) {
        if (!StringUtils.hasText(key)) {
            return;
        }
        redisTemplate.delete(key);
    }

    /**
     * 如果不存在则设置，并指定过期时间
     *
     * @param key           键
     * @param value         值
     * @param expireSeconds 过期时间（秒）
     * @return 是否设置成功
     */
    public boolean setIfAbsent(String key, Object value, long expireSeconds) {
        if (!StringUtils.hasText(key)) {
            return false;
        }
        long ttl = Math.max(1L, expireSeconds);
        Boolean result = redisTemplate.opsForValue().setIfAbsent(key, value, Duration.ofSeconds(ttl));
        return result != null && result;
    }

    // ==================== Hash 操作（按用户聚合的多设备 token 等） ====================

    /**
     * 写入 Hash 字段。
     *
     * @param key   Hash 键
     * @param field 字段
     * @param value 值
     */
    public void hset(String key, String field, Object value) {
        if (!StringUtils.hasText(key) || !StringUtils.hasText(field)) {
            return;
        }
        redisTemplate.opsForHash().put(key, field, value);
    }

    /**
     * 读取 Hash 单个字段。
     *
     * @param key   Hash 键
     * @param field 字段
     * @return 值，不存在返回 null
     */
    public Object hget(String key, String field) {
        if (!StringUtils.hasText(key) || !StringUtils.hasText(field)) {
            return null;
        }
        return redisTemplate.opsForHash().get(key, field);
    }

    /**
     * 读取 Hash 全部字段。
     *
     * @param key Hash 键
     * @return field → value 映射，不存在返回空 Map
     */
    public Map<Object, Object> hgetAll(String key) {
        if (!StringUtils.hasText(key)) {
            return Collections.emptyMap();
        }
        return redisTemplate.opsForHash().entries(key);
    }

    /**
     * 一次 pipeline 批量 HGET：对 {@code hashKeys[i]} 的 {@code fields[i]} 各发一条 HGET，<b>单次往返</b>拿回全部结果，
     * 顺序与入参一致（不存在的字段对应 null）。用于路由分桶批读（下行群聊/活跃会话对多个在线用户按各自 bucket 取路由），
     * 替代逐条 HGET 的 N 次往返，与旧 MGET 单次往返的成本对齐。
     *
     * @param hashKeys 每条 HGET 的 Hash 键（如各用户所属 bucket 键）
     * @param fields   每条 HGET 的字段（与 hashKeys 一一对应，如各用户 uid）
     * @return 值列表（顺序与入参一致，经 hashValue 反序列化器处理）
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public List<Object> hgetPipelined(List<String> hashKeys, List<String> fields) {
        if (hashKeys == null || hashKeys.isEmpty()) {
            return Collections.emptyList();
        }
        return redisTemplate.executePipelined(new SessionCallback<Object>() {
            @Override
            public Object execute(RedisOperations operations) {
                HashOperations hashOps = operations.opsForHash();
                for (int i = 0; i < hashKeys.size(); i++) {
                    hashOps.get(hashKeys.get(i), fields.get(i));
                }
                return null;
            }
        });
    }

    /**
     * 删除 Hash 字段。
     *
     * @param key    Hash 键
     * @param fields 字段
     */
    public void hdel(String key, Object... fields) {
        if (!StringUtils.hasText(key) || fields == null || fields.length == 0) {
            return;
        }
        redisTemplate.opsForHash().delete(key, fields);
    }

    /**
     * 设置键的过期时间（用于 token 续期）。
     *
     * @param key           键
     * @param expireSeconds 过期时间（秒）
     */
    public void expire(String key, long expireSeconds) {
        if (!StringUtils.hasText(key)) {
            return;
        }
        redisTemplate.expire(key, Duration.ofSeconds(Math.max(1L, expireSeconds)));
    }
}
