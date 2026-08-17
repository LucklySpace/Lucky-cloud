package com.xy.lucky.auth.service.impl;

import com.xy.lucky.auth.utils.RedisCache;
import com.xy.lucky.core.utils.AuthTokenKeys;
import com.xy.lucky.utils.json.JacksonUtils;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;

/**
 * 令牌 meta 槽存储：承载「旧 String 键 {@code im:auth:token:meta:{uid}:{deviceSlot}}」与
 * 「新 Hash 分桶 {@code im:auth:token:meta:bucket:{n}}（field={uid}:{deviceSlot}，字段级 TTL）」两套，
 * 由 {@link AuthTokenMetaStoreMode} 灰度切换。把「每（用户,设备槽）一个 key」压成 {@code META_BUCKET_COUNT}
 * 个桶，几亿量级下省掉海量键的顶层 dict + 独立 expires 开销。分桶下标计算收口在 {@link AuthTokenKeys}。
 *
 * <p><b>比 {@code UserRouteStore} 简单</b>：token meta 每设备槽是<b>独立值</b>、无 read-modify-write 竞争，
 * 故不需要 CAS / primary / mirror——写只需 {@code HSET + HPEXPIRE}（{@link #HASH_SET_PEXPIRE}），读只需 {@code HGET}。
 *
 * <p><b>字段级 TTL</b> 用 Redis 7.4 的 {@code HPEXPIRE}（{@code HSET} 会清字段既有 TTL，故一并重设）。依赖 <b>Redis ≥ 7.4</b>，
 * 启动期 {@link #verifyFieldTtlSupport()} 探测一次，写桶档位下不支持则 fail-fast。
 *
 * <p><b>序列化</b>：分桶侧 value 用 {@link JacksonUtils} 存 JSON 串（{@link StringRedisTemplate} 只吃 String）；
 * 旧键侧沿用 {@link RedisCache}（既有序列化器不变，迁移期不破坏在存 token）。两侧读出都归一为 {@code Map<String,Object>}，
 * 交由 {@code TokenMeta.fromCacheMap} 解析。
 *
 * <p><b>容错</b>：meta 缓存本就是尽力而为（旧 {@code RedisCache.set} 亦吞异常）——分桶读写失败只告警不抛，
 * DUAL 期读失败回退旧键、桶写失败同步 HDEL 该 field（防陈旧桶值遮蔽刚写好的旧键），避免 Redis 抖动直接打断登录/刷新。
 */
@Slf4j
@Component
public class AuthTokenMetaStore {

    /** Hash 字段无条件写入 + 设 field TTL。KEYS[1]=bucketKey；ARGV[1]=field；ARGV[2]=json；ARGV[3]=ttlMillis。恒返回 1。 */
    private static final DefaultRedisScript<Long> HASH_SET_PEXPIRE = new DefaultRedisScript<>("""
            redis.call('HSET', KEYS[1], ARGV[1], ARGV[2])
            redis.call('HPEXPIRE', KEYS[1], tonumber(ARGV[3]), 'FIELDS', 1, ARGV[1])
            return 1
            """, Long.class);

    /** 启动期 HPEXPIRE 能力探测：写一个探针字段设 1s 字段 TTL 后立即删键。不支持时 Lua 抛 unknown command。 */
    private static final DefaultRedisScript<Long> HPEXPIRE_PROBE = new DefaultRedisScript<>("""
            redis.call('HSET', KEYS[1], 'probe', '1')
            redis.call('HPEXPIRE', KEYS[1], 1000, 'FIELDS', 1, 'probe')
            redis.call('DEL', KEYS[1])
            return 1
            """, Long.class);

    private static final String HPEXPIRE_PROBE_KEY = AuthTokenKeys.META_KEY_PREFIX + "hpexpire-probe";

    private final StringRedisTemplate redis;
    private final HashOperations<String, String, String> hashOps;
    private final RedisCache redisCache;

    @Value("${lucky.im.auth.token.meta.store-mode:STRING_ONLY}")
    private AuthTokenMetaStoreMode mode = AuthTokenMetaStoreMode.STRING_ONLY;

    public AuthTokenMetaStore(StringRedisTemplate redis, RedisCache redisCache) {
        this.redis = redis;
        this.hashOps = redis.opsForHash();
        this.redisCache = redisCache;
    }

    /**
     * 启动期探测 Redis 是否支持字段级 TTL（{@code HPEXPIRE}，Redis ≥ 7.4）。
     * 写桶档位（DUAL / HASH_ONLY）下不支持即 fail-fast——否则每次登录/刷新的桶写都会静默失败，
     * HASH_ONLY 下等于全部用户刷新恒失败。STRING_ONLY 不探测（不触碰 Hash）。
     * 探测因连接问题失败（非 unknown command）只告警，交给后续健康检查，不因 Redis 瞬时抖动拒绝启动。
     */
    @PostConstruct
    void verifyFieldTtlSupport() {
        if (!mode.writesHash()) {
            return;
        }
        try {
            redis.execute(HPEXPIRE_PROBE, Collections.singletonList(HPEXPIRE_PROBE_KEY));
            log.info("令牌 meta 分桶字段级 TTL 探测通过: event=auth.token action=meta-hpexpire-probe status=success mode={}", mode);
        } catch (RuntimeException e) {
            if (isUnknownCommand(e)) {
                throw new IllegalStateException("lucky.im.auth.token.meta.store-mode=" + mode
                        + " 需要 Redis ≥ 7.4（HPEXPIRE 字段级 TTL），当前 Redis 不支持该命令；"
                        + "请升级 Redis 或回退 store-mode=STRING_ONLY。", e);
            }
            log.warn("令牌 meta 分桶字段级 TTL 探测未能完成（非命令不支持，疑为连接问题）: event=auth.token action=meta-hpexpire-probe status=degraded mode={} reason={}",
                    mode, e.getMessage());
        }
    }

    private static boolean isUnknownCommand(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            String msg = t.getMessage();
            if (msg != null) {
                String lower = msg.toLowerCase(Locale.ROOT);
                if (lower.contains("unknown") && lower.contains("command")) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * 写入令牌 meta（登录/刷新）。按 store-mode 写旧键 和/或 分桶 Hash 字段。
     *
     * @param ttlSeconds refresh 剩余秒数（= 字段/键 TTL）
     */
    public void write(String userId, String deviceId, Map<String, Object> meta, long ttlSeconds) {
        long ttlSec = Math.max(1L, ttlSeconds);
        if (mode.writesString()) {
            // 旧键沿用 RedisCache（内部已吞异常、best-effort）
            redisCache.set(AuthTokenKeys.metaLegacyKey(userId, deviceId), meta, ttlSec, TimeUnit.SECONDS);
        }
        if (mode.writesHash()) {
            hashWrite(userId, deviceId, meta, ttlSec);
        }
    }

    /**
     * 读取令牌 meta（刷新校验）。store-mode 决定先读桶（miss 时按需回退旧键）还是只读旧键；不存在返回 {@code null}。
     */
    public Map<String, Object> read(String userId, String deviceId) {
        return read(userId, deviceId, meta -> true);
    }

    /**
     * 读取令牌 meta，并允许调用方判定桶命中值是否可用。
     *
     * <p>DUAL 期桶写失败/双写只成功一半时，桶里可能残留<b>上一轮</b>的 meta（陈旧但未过期），会遮蔽刚写好的旧键。
     * 故 DUAL 下桶命中但 {@code bucketAcceptable} 判定不通过时回退旧键（旧键存在即以旧键为准；旧键也没有则仍返回桶值，
     * 让上层按「不匹配」而非「不存在」报错）。HASH_ONLY 无旧键可退，判定不参与。
     *
     * @param bucketAcceptable 桶命中值是否可信（如：其中 refreshToken 与本次请求一致）
     */
    public Map<String, Object> read(String userId, String deviceId, Predicate<Map<String, Object>> bucketAcceptable) {
        if (mode.readsHash()) {
            Map<String, Object> hit = hashRead(userId, deviceId);
            if (!mode.fallbackToString()) {
                return hit;
            }
            if (hit != null && bucketAcceptable.test(hit)) {
                return hit;
            }
            Map<String, Object> legacy = redisCache.get(AuthTokenKeys.metaLegacyKey(userId, deviceId));
            if (hit != null && legacy != null) {
                log.warn("令牌 meta 桶值陈旧，回退旧键: event=auth.token action=meta-bucket-read status=stale userId={}", userId);
            }
            return legacy != null ? legacy : hit;
        }
        return redisCache.get(AuthTokenKeys.metaLegacyKey(userId, deviceId));
    }

    // ==================== 分桶 Hash 内部 ====================

    private void hashWrite(String userId, String deviceId, Map<String, Object> meta, long ttlSeconds) {
        String bucketKey = AuthTokenKeys.metaBucketKey(userId);
        String field = AuthTokenKeys.metaBucketField(userId, deviceId);
        try {
            redis.execute(HASH_SET_PEXPIRE,
                    Collections.singletonList(bucketKey),
                    field,
                    JacksonUtils.toJSONString(meta),
                    Long.toString(TimeUnit.SECONDS.toMillis(ttlSeconds)));
        } catch (RuntimeException e) {
            log.warn("令牌 meta 分桶写入失败，交由下次刷新自愈: event=auth.token action=meta-bucket-write status=degraded userId={} reason={}",
                    userId, e.getMessage());
            if (mode.fallbackToString()) {
                // DUAL：桶里可能残留上一轮 meta，同步删掉该 field，读侧才能干净回退到刚写好的旧键
                hashDeleteQuietly(bucketKey, field, userId);
            }
        }
    }

    private void hashDeleteQuietly(String bucketKey, String field, String userId) {
        try {
            hashOps.delete(bucketKey, field);
        } catch (RuntimeException e) {
            log.warn("令牌 meta 分桶陈旧字段清理失败: event=auth.token action=meta-bucket-hdel status=degraded userId={} reason={}",
                    userId, e.getMessage());
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> hashRead(String userId, String deviceId) {
        try {
            String json = hashOps.get(AuthTokenKeys.metaBucketKey(userId), AuthTokenKeys.metaBucketField(userId, deviceId));
            if (json == null || json.isEmpty()) {
                return null;
            }
            return JacksonUtils.parseObject(json, Map.class);
        } catch (RuntimeException e) {
            log.warn("令牌 meta 分桶读取失败，按 miss 处理（DUAL 期回退旧键）: event=auth.token action=meta-bucket-read status=degraded userId={} reason={}",
                    userId, e.getMessage());
            return null;
        }
    }
}
