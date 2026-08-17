package com.xy.lucky.connect.redis;

import com.xy.lucky.connect.utils.JacksonUtil;
import com.xy.lucky.core.constants.RouteKeys;
import com.xy.lucky.core.enums.RouteReadMode;
import com.xy.lucky.core.enums.RouteWriteMode;
import com.xy.lucky.core.model.IMRegisterUser;
import com.xy.lucky.core.model.IMRouteValue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link UserRouteStore} 存储路由（String / Hash / 主从镜像）的<b>契约</b>单测：mock 掉 Redis，只钉住
 * 「按 write-mode/read-mode 打哪套键、走哪条命令、是否镜像」。Lua 脚本本身（CAS、HPTTL/HPEXPIRE 保留）
 * 的真实语义由连真 Redis 7.4 的手动集成测试覆盖。
 */
@SuppressWarnings({"unchecked", "rawtypes"})
class UserRouteStoreTest {

    private static final String USER = "10001";
    private static final String LEGACY = RouteKeys.legacyStringKey(USER);   // im:user:10001
    private static final String BUCKET = RouteKeys.bucketKey(USER);         // im:route:{bucket}

    private StringRedisTemplate redis;
    private ValueOperations<String, String> valueOps;
    private HashOperations hashOps;
    private UserRouteStore store;

    @BeforeEach
    void setUp() {
        redis = mock(StringRedisTemplate.class);
        valueOps = mock(ValueOperations.class);
        hashOps = mock(HashOperations.class);
        when(redis.opsForValue()).thenReturn(valueOps);
        when(redis.opsForHash()).thenReturn(hashOps); // 构造器会缓存 hashOps
        // Lua 脚本默认返回 1（已应用）；具体命中哪套键由 keys 捕获断言
        when(redis.execute(any(RedisScript.class), anyList(), any(Object[].class))).thenReturn(1L);
        store = new UserRouteStore(redis);
    }

    private void writeMode(RouteWriteMode mode) {
        ReflectionTestUtils.setField(store, "writeMode", mode);
    }

    private void readMode(RouteReadMode mode) {
        ReflectionTestUtils.setField(store, "readMode", mode);
    }

    // —— readForUpdate：读 primary ——

    @Test
    void readForUpdate_stringPrimary_readsLegacyKey() {
        writeMode(RouteWriteMode.STRING_ONLY);
        when(valueOps.get(LEGACY)).thenReturn("v");
        assertThat(store.readForUpdate(USER)).isEqualTo("v");
        verify(hashOps, never()).get(any(), any());
    }

    @Test
    void readForUpdate_hashPrimary_readsBucketField() {
        writeMode(RouteWriteMode.HASH_ONLY);
        when(hashOps.get(BUCKET, USER)).thenReturn("v");
        assertThat(store.readForUpdate(USER)).isEqualTo("v");
        verify(valueOps, never()).get(any());
    }

    /** DUAL_HASH_PRIMARY：Hash miss 回退读 String 镜像（切主前登录的存量路由只在 String 里，作为合并基准）。 */
    @Test
    void readForUpdate_dualHashPrimary_hashMiss_fallsBackToString() {
        writeMode(RouteWriteMode.DUAL_HASH_PRIMARY);
        when(hashOps.get(BUCKET, USER)).thenReturn(null);
        when(valueOps.get(LEGACY)).thenReturn("legacy-v");

        assertThat(store.readForUpdate(USER)).isEqualTo("legacy-v");
        UserRouteStore.Snapshot snapshot = store.readSnapshot(USER);
        assertThat(snapshot.value()).isEqualTo("legacy-v");
        assertThat(snapshot.primaryHit()).as("回退值不是 primary 命中，写入须走 createIfAbsent").isFalse();
    }

    @Test
    void readForUpdate_dualHashPrimary_hashHit_doesNotTouchString() {
        writeMode(RouteWriteMode.DUAL_HASH_PRIMARY);
        when(hashOps.get(BUCKET, USER)).thenReturn("hash-v");

        assertThat(store.readSnapshot(USER)).isEqualTo(new UserRouteStore.Snapshot("hash-v", true));
        verify(valueOps, never()).get(any());
    }

    /** HASH_ONLY 无镜像可回退：miss 就是无记录。 */
    @Test
    void readForUpdate_hashOnly_miss_noFallback() {
        writeMode(RouteWriteMode.HASH_ONLY);
        when(hashOps.get(BUCKET, USER)).thenReturn(null);

        assertThat(store.readForUpdate(USER)).isNull();
        verify(valueOps, never()).get(any());
    }

    // —— upsertDrivers：读基准 → 合并 → 创建/CAS ——

    private static String slim(String userLevelBroker, Map<String, IMRouteValue.Driver> drivers) {
        return JacksonUtil.toJSONString(new IMRouteValue().setBrokerId(userLevelBroker).setDrivers(drivers));
    }

    private static IMRouteValue.Driver driver(String type, String broker) {
        return new IMRouteValue.Driver(type, broker, "1");
    }

    /** primary 命中：合并进已有 driver 后走 CAS（expected=原始串），他端 driver 保留。 */
    @Test
    void upsertDrivers_primaryHit_mergesAndCompareAndSets() {
        writeMode(RouteWriteMode.STRING_ONLY);
        String current = slim("other", Map.of("DESKTOP", driver("mac", "other")));
        when(valueOps.get(LEGACY)).thenReturn(current);

        store.upsertDrivers(USER, "me", Map.of("MOBILE", driver("android", "me")), 120_000L);

        ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
        verify(redis, times(1)).execute(any(RedisScript.class), eq(List.of(LEGACY)), args.capture());
        assertThat(args.getValue()[0]).as("CAS expected=原始串").isEqualTo(current);
        IMRouteValue written = RouteValueCodec.decode((String) args.getValue()[1]).orElseThrow();
        assertThat(written.getBrokerId()).isEqualTo("me");
        assertThat(written.getDrivers()).containsOnlyKeys("DESKTOP", "MOBILE");
        assertThat(written.getDrivers().get("DESKTOP").brokerId()).isEqualTo("other");
        verify(valueOps, never()).setIfAbsent(any(), any(), any(java.time.Duration.class));
    }

    /** DUAL_HASH_PRIMARY 回退基准：合并 String 里的他端 driver 后在 Hash 走 createIfAbsent（而非对不存在的字段 CAS）。 */
    @Test
    void upsertDrivers_dualHashPrimary_fallbackBase_createsMergedInHash() {
        writeMode(RouteWriteMode.DUAL_HASH_PRIMARY);
        when(hashOps.get(BUCKET, USER)).thenReturn(null);
        when(valueOps.get(LEGACY)).thenReturn(slim("other", Map.of("DESKTOP", driver("mac", "other"))));

        store.upsertDrivers(USER, "me", Map.of("MOBILE", driver("android", "me")), 120_000L);

        // primary = 一次 HASH_CREATE（bucket）；mirror = String，走 valueOps.set(legacy)
        ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
        verify(redis, times(1)).execute(any(RedisScript.class), eq(List.of(BUCKET)), args.capture());
        // HASH_CREATE 参数：[field, value, ttl]
        assertThat(args.getValue()[0]).isEqualTo(USER);
        IMRouteValue written = RouteValueCodec.decode((String) args.getValue()[1]).orElseThrow();
        assertThat(written.getDrivers()).as("他节点 driver 不能因 Hash 缺字段而丢").containsOnlyKeys("DESKTOP", "MOBILE");
        verify(valueOps).set(eq(LEGACY), any(String.class), any(java.time.Duration.class)); // 镜像回 String
    }

    /** 无记录：直接创建。 */
    @Test
    void upsertDrivers_noRecord_createsIfAbsent() {
        writeMode(RouteWriteMode.STRING_ONLY);
        when(valueOps.get(LEGACY)).thenReturn(null);
        when(valueOps.setIfAbsent(eq(LEGACY), any(String.class), any(java.time.Duration.class))).thenReturn(true);

        store.upsertDrivers(USER, "me", Map.of("WEB", driver("web", "me")), 120_000L);

        verify(valueOps).setIfAbsent(eq(LEGACY), any(String.class), any(java.time.Duration.class));
        verify(redis, never()).execute(any(RedisScript.class), anyList(), any(Object[].class));
    }

    /** 旧线格式记录：回退解析后合并，不能把他端 driver 当无记录整份覆盖。 */
    @Test
    void upsertDrivers_legacyFormat_mergesInsteadOfOverwriting() {
        writeMode(RouteWriteMode.STRING_ONLY);
        Map<String, IMRegisterUser.Driver> legacyDrivers = new HashMap<>();
        legacyDrivers.put("DESKTOP", new IMRegisterUser.Driver("req", "mac", "other", "5"));
        String legacy = JacksonUtil.toJSONString(new IMRegisterUser().setUserId(USER).setBrokerId("other").setDrivers(legacyDrivers));
        when(valueOps.get(LEGACY)).thenReturn(legacy);

        store.upsertDrivers(USER, "me", Map.of("MOBILE", driver("android", "me")), 120_000L);

        ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
        verify(redis).execute(any(RedisScript.class), eq(List.of(LEGACY)), args.capture());
        assertThat(args.getValue()[0]).isEqualTo(legacy);
        IMRouteValue written = RouteValueCodec.decode((String) args.getValue()[1]).orElseThrow();
        assertThat(written.getDrivers()).containsOnlyKeys("DESKTOP", "MOBILE");
        assertThat(written.getDrivers().get("DESKTOP")).isEqualTo(new IMRouteValue.Driver("mac", "other", "5"));
    }

    /** 基准存在但两种格式都解析不了：不当无记录（不走 create），显式按新建覆盖但仍以原始串 CAS。 */
    @Test
    void upsertDrivers_unparsable_overwritesViaCasNotCreate() {
        writeMode(RouteWriteMode.STRING_ONLY);
        when(valueOps.get(LEGACY)).thenReturn("garbage");

        store.upsertDrivers(USER, "me", Map.of("MOBILE", driver("android", "me")), 120_000L);

        ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
        verify(redis).execute(any(RedisScript.class), eq(List.of(LEGACY)), args.capture());
        assertThat(args.getValue()[0]).isEqualTo("garbage");
        IMRouteValue written = RouteValueCodec.decode((String) args.getValue()[1]).orElseThrow();
        assertThat(written.getDrivers()).containsOnlyKeys("MOBILE");
        verify(valueOps, never()).setIfAbsent(any(), any(), any(java.time.Duration.class));
    }

    /** CAS 持续冲突：重试耗尽后兜底强写（last-writer）。 */
    @Test
    void upsertDrivers_casKeepsConflicting_fallsBackToForceSet() {
        writeMode(RouteWriteMode.STRING_ONLY);
        when(valueOps.get(LEGACY)).thenReturn(slim("other", Map.of("DESKTOP", driver("mac", "other"))));
        when(redis.execute(any(RedisScript.class), anyList(), any(Object[].class))).thenReturn(0L);

        store.upsertDrivers(USER, "me", Map.of("MOBILE", driver("android", "me")), 120_000L);

        verify(redis, times(5)).execute(any(RedisScript.class), eq(List.of(LEGACY)), any(Object[].class));
        verify(valueOps).set(eq(LEGACY), any(String.class), any(java.time.Duration.class));
    }

    // —— compareAndSet：primary 命中 + 镜像 ——

    @Test
    void compareAndSet_stringOnly_onlyLegacyKey_noMirror() {
        writeMode(RouteWriteMode.STRING_ONLY);
        assertThat(store.compareAndSet(USER, "old", "new", 120_000L)).isTrue();

        ArgumentCaptor<List> keys = ArgumentCaptor.forClass(List.class);
        verify(redis, times(1)).execute(any(RedisScript.class), keys.capture(), any(Object[].class));
        assertThat(keys.getValue()).containsExactly(LEGACY);
    }

    @Test
    void compareAndSet_dualStringPrimary_casLegacy_thenMirrorsHash() {
        writeMode(RouteWriteMode.DUAL_STRING_PRIMARY);
        assertThat(store.compareAndSet(USER, "old", "new", 120_000L)).isTrue();

        // 一次 primary（String CAS，key=legacy）+ 一次 mirror（Hash SET，key=bucket）
        ArgumentCaptor<List> keys = ArgumentCaptor.forClass(List.class);
        verify(redis, times(2)).execute(any(RedisScript.class), keys.capture(), any(Object[].class));
        assertThat(keys.getAllValues().stream().map(l -> l.get(0)))
                .containsExactlyInAnyOrder(LEGACY, BUCKET);
    }

    @Test
    void compareAndSet_hashOnly_onlyBucket_noMirror() {
        writeMode(RouteWriteMode.HASH_ONLY);
        assertThat(store.compareAndSet(USER, "old", "new", 120_000L)).isTrue();

        ArgumentCaptor<List> keys = ArgumentCaptor.forClass(List.class);
        verify(redis, times(1)).execute(any(RedisScript.class), keys.capture(), any(Object[].class));
        assertThat(keys.getValue()).containsExactly(BUCKET);
    }

    @Test
    void compareAndSet_delete_dualHashPrimary_mirrorsStringDelete() {
        writeMode(RouteWriteMode.DUAL_HASH_PRIMARY);
        assertThat(store.compareAndSet(USER, "old", UserRouteStore.DELETE, 120_000L)).isTrue();

        // primary = Hash CAS（execute on bucket）；mirror = String，删除走 redis.delete(legacy)
        ArgumentCaptor<List> keys = ArgumentCaptor.forClass(List.class);
        verify(redis, times(1)).execute(any(RedisScript.class), keys.capture(), any(Object[].class));
        assertThat(keys.getValue()).containsExactly(BUCKET);
        verify(redis).delete(LEGACY);
    }

    // —— createIfAbsent ——

    @Test
    void createIfAbsent_stringOnly_usesSetIfAbsent() {
        writeMode(RouteWriteMode.STRING_ONLY);
        when(valueOps.setIfAbsent(eq(LEGACY), eq("v"), any(java.time.Duration.class))).thenReturn(true);
        assertThat(store.createIfAbsent(USER, "v", 120_000L)).isTrue();
        verify(redis, never()).execute(any(RedisScript.class), anyList(), any(Object[].class));
    }

    @Test
    void createIfAbsent_hashOnly_usesHashCreateScript() {
        writeMode(RouteWriteMode.HASH_ONLY);
        assertThat(store.createIfAbsent(USER, "v", 120_000L)).isTrue();
        ArgumentCaptor<List> keys = ArgumentCaptor.forClass(List.class);
        verify(redis, times(1)).execute(any(RedisScript.class), keys.capture(), any(Object[].class));
        assertThat(keys.getValue()).containsExactly(BUCKET);
    }

    // —— readRoute：读侧模式 ——

    @Test
    void readRoute_stringOnly_readsLegacy() {
        readMode(RouteReadMode.STRING_ONLY);
        when(valueOps.get(LEGACY)).thenReturn("v");
        assertThat(store.readRoute(USER)).isEqualTo("v");
        verify(hashOps, never()).get(any(), any());
    }

    @Test
    void readRoute_hashFirst_hit_doesNotFallBack() {
        readMode(RouteReadMode.HASH_FIRST);
        when(hashOps.get(BUCKET, USER)).thenReturn("v");
        assertThat(store.readRoute(USER)).isEqualTo("v");
        verify(valueOps, never()).get(any());
    }

    @Test
    void readRoute_hashFirst_miss_fallsBackToLegacy() {
        readMode(RouteReadMode.HASH_FIRST);
        when(hashOps.get(BUCKET, USER)).thenReturn(null);
        when(valueOps.get(LEGACY)).thenReturn("legacy-v");
        assertThat(store.readRoute(USER)).isEqualTo("legacy-v");
    }

    @Test
    void readRoute_hashOnly_miss_returnsNullNoFallback() {
        readMode(RouteReadMode.HASH_ONLY);
        when(hashOps.get(BUCKET, USER)).thenReturn(null);
        assertThat(store.readRoute(USER)).isNull();
        verify(valueOps, never()).get(any());
    }
}
