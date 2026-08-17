package com.xy.lucky.auth.service.impl;

import com.xy.lucky.auth.utils.RedisCache;
import com.xy.lucky.core.utils.AuthTokenKeys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisSystemException;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link AuthTokenMetaStore} 三档灰度路由 + {@link AuthTokenKeys} meta 键格式的锁定用例（纯 mock，无需真 Redis）。
 */
@SuppressWarnings("unchecked")
class AuthTokenMetaStoreTest {

    private static final String UID = "1001";
    private static final String DEVICE = "dev1";

    private StringRedisTemplate redis;
    // opsForHash() 的泛型方法在 when() 处无目标类型 → 推断为 <String,Object,Object>；store 侧运行时擦除，get 返回的 String 照常
    private HashOperations<String, Object, Object> hashOps;
    private RedisCache redisCache;
    private AuthTokenMetaStore store;

    private String legacyKey;
    private String bucketKey;
    private String field;

    @BeforeEach
    void setUp() {
        redis = mock(StringRedisTemplate.class);
        hashOps = mock(HashOperations.class);
        when(redis.opsForHash()).thenReturn(hashOps);
        redisCache = mock(RedisCache.class);
        store = new AuthTokenMetaStore(redis, redisCache);

        legacyKey = AuthTokenKeys.metaLegacyKey(UID, DEVICE);
        bucketKey = AuthTokenKeys.metaBucketKey(UID);
        field = AuthTokenKeys.metaBucketField(UID, DEVICE);
    }

    private void mode(AuthTokenMetaStoreMode m) {
        ReflectionTestUtils.setField(store, "mode", m);
    }

    // ==================== 键格式（收口于 AuthTokenKeys） ====================

    @Test
    void keyFormatsAreStableAndByteIdentical() {
        // 旧键与迁移前完全一致；无 deviceId 回退默认槽 "-"
        assertThat(legacyKey).isEqualTo("im:auth:token:meta:1001:dev1");
        assertThat(AuthTokenKeys.metaLegacyKey(UID, null)).isEqualTo("im:auth:token:meta:1001:-");
        // 桶键用 String.hashCode + floorMod，稳定可复现
        assertThat(bucketKey).isEqualTo("im:auth:token:meta:bucket:" + Math.floorMod(UID.hashCode(), AuthTokenKeys.META_BUCKET_COUNT));
        assertThat(AuthTokenKeys.metaBucketKey(UID)).isEqualTo(bucketKey);
        // 桶内字段带 uid 防跨用户碰撞
        assertThat(field).isEqualTo("1001:dev1");
        assertThat(AuthTokenKeys.metaBucketField(UID, null)).isEqualTo("1001:-");
    }

    // ==================== STRING_ONLY（默认，零变化） ====================

    @Test
    void stringOnly_writesLegacyOnly_readsLegacyOnly() {
        mode(AuthTokenMetaStoreMode.STRING_ONLY);
        when(redisCache.get(legacyKey)).thenReturn(Map.of("accessToken", "a"));

        store.write(UID, DEVICE, Map.of("accessToken", "a"), 100L);
        store.read(UID, DEVICE);

        verify(redisCache).set(eq(legacyKey), any(), eq(100L), eq(TimeUnit.SECONDS));
        verify(redisCache).get(legacyKey);
        // 从不碰分桶 Hash
        verify(redis, never()).execute(any(RedisScript.class), anyList(), any(), any(), any());
        verify(hashOps, never()).get(any(), any());
    }

    // ==================== DUAL（双写；读先桶后旧键回退） ====================

    @Test
    void dual_writesBothStores() {
        mode(AuthTokenMetaStoreMode.DUAL);

        store.write(UID, DEVICE, Map.of("accessToken", "a"), 100L);

        verify(redisCache).set(eq(legacyKey), any(), eq(100L), eq(TimeUnit.SECONDS));
        // 分桶写：KEYS=[bucketKey]，ARGV=[field, json, ttlMillis]
        verify(redis).execute(any(RedisScript.class), eq(Collections.singletonList(bucketKey)), eq(field), anyString(), anyString());
    }

    @Test
    void dual_readsHashFirst_thenFallsBackToLegacyOnMiss() {
        mode(AuthTokenMetaStoreMode.DUAL);
        // 桶命中 → 直接返回、不读旧键
        when(hashOps.get(bucketKey, field)).thenReturn("{\"accessToken\":\"h\",\"tokenVersion\":0}");
        Map<String, Object> hit = store.read(UID, DEVICE);
        assertThat(hit).containsEntry("accessToken", "h");
        verify(redisCache, never()).get(anyString());

        // 桶 miss → 回退旧键
        when(hashOps.get(bucketKey, field)).thenReturn(null);
        when(redisCache.get(legacyKey)).thenReturn(Map.of("accessToken", "legacy"));
        Map<String, Object> fallback = store.read(UID, DEVICE);
        assertThat(fallback).containsEntry("accessToken", "legacy");
        verify(redisCache).get(legacyKey);
    }

    /** DUAL：桶命中但调用方判定不可信（refreshToken 不匹配=陈旧桶值）→ 回退旧键；旧键也没有则仍返回桶值。 */
    @Test
    void dual_staleBucketHitFallsBackToLegacy() {
        mode(AuthTokenMetaStoreMode.DUAL);
        when(hashOps.get(bucketKey, field)).thenReturn("{\"refreshToken\":\"stale\"}");
        when(redisCache.get(legacyKey)).thenReturn(Map.of("refreshToken", "fresh"));

        Map<String, Object> hit = store.read(UID, DEVICE, meta -> "fresh".equals(meta.get("refreshToken")));
        assertThat(hit).containsEntry("refreshToken", "fresh");

        // 旧键缺失：返回桶值，让上层按「不匹配」而非「不存在」处理
        when(redisCache.get(legacyKey)).thenReturn(null);
        Map<String, Object> onlyBucket = store.read(UID, DEVICE, meta -> false);
        assertThat(onlyBucket).containsEntry("refreshToken", "stale");
    }

    /** DUAL：桶写失败 → 同步 HDEL 该 field，防陈旧桶值遮蔽刚写好的旧键；旧键写入不受影响。 */
    @Test
    void dual_bucketWriteFailureDeletesStaleField() {
        mode(AuthTokenMetaStoreMode.DUAL);
        when(redis.execute(any(RedisScript.class), anyList(), any(), any(), any()))
                .thenThrow(new RedisSystemException("boom", new RuntimeException()));

        store.write(UID, DEVICE, Map.of("accessToken", "a"), 100L);

        verify(redisCache).set(eq(legacyKey), any(), eq(100L), eq(TimeUnit.SECONDS));
        verify(hashOps).delete(bucketKey, field);
    }

    /** HASH_ONLY：桶写失败不做 HDEL（无旧键可退，删了只会把「不匹配」变「不存在」）。 */
    @Test
    void hashOnly_bucketWriteFailureDoesNotDelete() {
        mode(AuthTokenMetaStoreMode.HASH_ONLY);
        when(redis.execute(any(RedisScript.class), anyList(), any(), any(), any()))
                .thenThrow(new RedisSystemException("boom", new RuntimeException()));

        store.write(UID, DEVICE, Map.of("accessToken", "a"), 100L);

        verify(hashOps, never()).delete(any(), any());
    }

    // ==================== 启动期 HPEXPIRE 探测 ====================

    /** STRING_ONLY 不探测（不触碰 Hash）。 */
    @Test
    void probe_stringOnlySkips() {
        mode(AuthTokenMetaStoreMode.STRING_ONLY);
        store.verifyFieldTtlSupport();
        verify(redis, never()).execute(any(RedisScript.class), anyList());
    }

    /** 写桶档位下 Redis 不支持 HPEXPIRE（unknown command）→ fail-fast。 */
    @Test
    void probe_unsupportedHpexpireFailsFastInHashModes() {
        for (AuthTokenMetaStoreMode m : List.of(AuthTokenMetaStoreMode.DUAL, AuthTokenMetaStoreMode.HASH_ONLY)) {
            mode(m);
            when(redis.execute(any(RedisScript.class), anyList())).thenThrow(new RedisSystemException(
                    "Error in execution", new RuntimeException("ERR Unknown Redis command called from script")));
            assertThatThrownBy(store::verifyFieldTtlSupport)
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("Redis ≥ 7.4");
        }
    }

    /** 探测通过 / 连接类失败（非 unknown command）不阻断启动。 */
    @Test
    void probe_successOrConnectivityFailureDoesNotBlockStartup() {
        mode(AuthTokenMetaStoreMode.HASH_ONLY);
        when(redis.execute(any(RedisScript.class), anyList())).thenReturn(1L);
        assertThatCode(store::verifyFieldTtlSupport).doesNotThrowAnyException();

        when(redis.execute(any(RedisScript.class), anyList()))
                .thenThrow(new RedisSystemException("Connection refused", new RuntimeException()));
        assertThatCode(store::verifyFieldTtlSupport).doesNotThrowAnyException();
    }

    // ==================== HASH_ONLY（只桶，无回退） ====================

    @Test
    void hashOnly_writesHashOnly_readsHashNoFallback() {
        mode(AuthTokenMetaStoreMode.HASH_ONLY);

        store.write(UID, DEVICE, Map.of("accessToken", "a"), 100L);
        verify(redis).execute(any(RedisScript.class), eq(Collections.singletonList(bucketKey)), eq(field), anyString(), anyString());
        verify(redisCache, never()).set(anyString(), any(), anyLong(), any(TimeUnit.class));

        // 桶 miss 直接 null，不回退旧键
        when(hashOps.get(bucketKey, field)).thenReturn(null);
        assertThat(store.read(UID, DEVICE)).isNull();
        verify(redisCache, never()).get(anyString());
    }
}
