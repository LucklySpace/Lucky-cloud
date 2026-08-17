package com.xy.lucky.message.message;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.xy.lucky.core.constants.RouteKeys;
import com.xy.lucky.core.enums.RouteReadMode;
import com.xy.lucky.core.model.IMRouteValue;
import com.xy.lucky.message.config.RouteRegistryCacheProperties;
import com.xy.lucky.message.utils.RedisUtil;
import com.xy.lucky.utils.json.JacksonUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 下行路由注册表读取器：在读路由与业务之间加一层进程内 Caffeine 短 TTL 缓存，收敛热路径
 * （群聊/活跃会话对相同在线用户反复路由）的 Redis 读放大。<b>im-message 侧的唯一路由读入口</b>。
 *
 * <p>存储灰度：由 {@link RouteReadMode} 决定读旧 String 键 {@code im:user:{uid}} 还是新 Hash 桶
 * {@code im:route:{bucket}} 的 uid 字段——{@code HASH_FIRST} 先读 Hash、miss 回退旧键（接住尚未刷进 Hash 的
 * 存量路由），{@code HASH_ONLY} 只读 Hash。批读把「按各用户 bucket 的 HGET」压进<b>单次 pipeline</b>，
 * 成本与旧 MGET 单次往返对齐。默认 {@code STRING_ONLY} = 改造前行为。
 *
 * <p>只缓存<b>在线正结果</b>（Caffeine 不能存 null）：离线用户返回 null 但不入缓存——否则刚上线用户会在 TTL 窗口内
 * 被误判离线。在线路由的陈旧由 {@code ttlMs} 上限约束，误投旧节点由连接侧 {@code NO_ROUTE} → 转离线兜底接住，
 * 且编排器收到 {@code NO_ROUTE} 时 {@link #invalidate(String)} 该用户强制回源。
 *
 * <p>关闭（{@code enabled=false} 或 {@code ttlMs<=0}）时全部直穿 Redis，行为与改造前一致。
 *
 * @see RouteRegistryCacheProperties
 */
@Component
public class RouteRegistryReader {

    private final RedisUtil redisUtil;
    private final boolean enabled;
    /** 仅缓存在线正结果（userId → 路由值）。离线不入缓存，故 {@code getIfPresent==null} 恒表示未命中而非「已知离线」。 */
    private final Cache<String, IMRouteValue> cache;

    @Value("${lucky.im.route.read-mode:STRING_ONLY}")
    private RouteReadMode readMode = RouteReadMode.STRING_ONLY;

    public RouteRegistryReader(RedisUtil redisUtil, RouteRegistryCacheProperties properties) {
        this.redisUtil = redisUtil;
        this.enabled = properties.isEnabled() && properties.getTtlMs() > 0;
        this.cache = enabled
                ? Caffeine.newBuilder()
                    .expireAfterWrite(Duration.ofMillis(properties.getTtlMs()))
                    .maximumSize(Math.max(1, properties.getMaxSize()))
                    .build()
                : null;
    }

    public boolean isEnabled() {
        return enabled;
    }

    /**
     * 读单个用户路由：命中缓存直接返回；未命中回 Redis，在线结果顺手写缓存，离线（null）不缓存。
     *
     * @return 在线路由值；用户离线或 userId 空时返回 {@code null}
     */
    public IMRouteValue read(String userId) {
        if (!StringUtils.hasText(userId)) {
            return null;
        }
        if (!enabled) {
            return fetchFromRedis(userId);
        }
        IMRouteValue cached = cache.getIfPresent(userId);
        if (cached != null) {
            return cached;
        }
        IMRouteValue fresh = fetchFromRedis(userId);
        if (fresh != null) {
            cache.put(userId, fresh);
        }
        return fresh;
    }

    /**
     * 批量读用户路由：命中缓存的直接复用，未命中的合并回源（Hash 走单次 pipeline HGET，String 走单次 MGET），
     * 在线结果回填缓存。
     *
     * @return userId → 在线路由值；离线用户<b>不出现在返回 Map 中</b>（调用方 {@code get} 得 null 即当离线）。
     */
    public Map<String, IMRouteValue> readAll(Collection<String> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }
        Map<String, IMRouteValue> result = new HashMap<>(Math.max(16, userIds.size() * 2));
        List<String> misses = new ArrayList<>();
        for (String userId : userIds) {
            if (!StringUtils.hasText(userId)) {
                continue;
            }
            IMRouteValue cached = enabled ? cache.getIfPresent(userId) : null;
            if (cached != null) {
                result.put(userId, cached);
            } else {
                misses.add(userId);
            }
        }
        if (!misses.isEmpty()) {
            fetchMisses(misses, result);
        }
        return result;
    }

    /** 失效单个用户的缓存路由：收到 {@code NO_ROUTE}（路由指向失效节点）时调用，下一条即回源取新路由。 */
    public void invalidate(String userId) {
        if (enabled && StringUtils.hasText(userId)) {
            cache.invalidate(userId);
        }
    }

    private IMRouteValue fetchFromRedis(String userId) {
        if (readMode.readsHash()) {
            IMRouteValue rv = toRouteValue(redisUtil.hget(RouteKeys.bucketKey(userId), userId));
            if (rv != null) {
                return rv;
            }
            if (!readMode.fallbackToString()) {
                return null;
            }
        }
        return toRouteValue(redisUtil.get(RouteKeys.legacyStringKey(userId)));
    }

    /** 未命中集合回源：Hash 单次 pipeline HGET（按各用户 bucket），仍缺的再按 read-mode 回退单次 MGET 旧键。 */
    private void fetchMisses(List<String> misses, Map<String, IMRouteValue> result) {
        List<String> pending = misses;
        if (readMode.readsHash()) {
            List<String> bucketKeys = new ArrayList<>(misses.size());
            for (String userId : misses) {
                bucketKeys.add(RouteKeys.bucketKey(userId));
            }
            List<Object> values = redisUtil.hgetPipelined(bucketKeys, misses);
            List<String> stillMissing = readMode.fallbackToString() ? new ArrayList<>() : null;
            for (int i = 0; i < misses.size(); i++) {
                Object value = values != null && values.size() > i ? values.get(i) : null;
                IMRouteValue rv = toRouteValue(value);
                if (rv != null) {
                    putResult(result, misses.get(i), rv);
                } else if (stillMissing != null) {
                    stillMissing.add(misses.get(i));
                }
            }
            if (stillMissing == null || stillMissing.isEmpty()) {
                return;
            }
            pending = stillMissing;
        }
        // STRING_ONLY 直读，或 HASH_FIRST 的 Hash miss 回退：单次 MGET 旧 String 键
        List<String> keys = new ArrayList<>(pending.size());
        for (String userId : pending) {
            keys.add(RouteKeys.legacyStringKey(userId));
        }
        List<Object> records = redisUtil.batchGet(keys);
        for (int i = 0; i < pending.size(); i++) {
            Object record = records != null && records.size() > i ? records.get(i) : null;
            IMRouteValue rv = toRouteValue(record);
            if (rv != null) {
                putResult(result, pending.get(i), rv);
            }
        }
    }

    private void putResult(Map<String, IMRouteValue> result, String userId, IMRouteValue rv) {
        result.put(userId, rv);
        if (enabled) {
            cache.put(userId, rv);
        }
    }

    /**
     * 兼容注册表的双 Jackson 契约：RedisTemplate 反序列化可能已产出 {@link IMRouteValue} 实例，
     * 也可能是需再解析的原始载荷（见 {@link IMRouteValue.Driver} 关于 loginTime 用 String 承载的说明）。
     */
    private IMRouteValue toRouteValue(Object data) {
        if (Objects.isNull(data)) {
            return null;
        }
        if (data instanceof IMRouteValue rv) {
            return rv;
        }
        return JacksonUtils.parseObject(data, IMRouteValue.class);
    }
}
