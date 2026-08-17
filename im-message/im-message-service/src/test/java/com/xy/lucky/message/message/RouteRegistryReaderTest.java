package com.xy.lucky.message.message;

import com.xy.lucky.core.constants.RouteKeys;
import com.xy.lucky.core.enums.RouteReadMode;
import com.xy.lucky.core.model.IMRouteValue;
import com.xy.lucky.message.config.RouteRegistryCacheProperties;
import com.xy.lucky.message.utils.RedisUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link RouteRegistryReader} 单测：命中/未命中/批量合并/失效/关闭直穿，以及<b>存储灰度读模式</b>
 * （STRING_ONLY 读旧键、HASH_FIRST 先 Hash 后回退、HASH_ONLY 只读 Hash）。
 * 只缓存在线正结果——离线（null）绝不入缓存，保证刚上线用户不被短暂误判离线。
 */
@ExtendWith(MockitoExtension.class)
class RouteRegistryReaderTest {

    @Mock
    private RedisUtil redisUtil;

    private static String legacy(String userId) {
        return RouteKeys.legacyStringKey(userId);
    }

    private static String bucket(String userId) {
        return RouteKeys.bucketKey(userId);
    }

    private static IMRouteValue online(String broker) {
        return new IMRouteValue().setBrokerId(broker);
    }

    private RouteRegistryReader enabledReader() {
        RouteRegistryCacheProperties props = new RouteRegistryCacheProperties();
        props.setEnabled(true);
        props.setTtlMs(60_000L); // 大 TTL：避免单测期间条目过期造成抖动
        props.setMaxSize(1000L);
        return new RouteRegistryReader(redisUtil, props);
    }

    private RouteRegistryReader disabledReader() {
        RouteRegistryCacheProperties props = new RouteRegistryCacheProperties();
        props.setEnabled(false);
        return new RouteRegistryReader(redisUtil, props);
    }

    // ==================== 单读：命中 / 未命中（STRING_ONLY 默认） ====================

    /** 首读回源并缓存在线结果，二读命中缓存不再打 Redis。 */
    @Test
    void readCachesOnlineResultAndServesSecondReadFromCache() {
        RouteRegistryReader reader = enabledReader();
        IMRouteValue user = online("broker-1");
        when(redisUtil.get(legacy("u1"))).thenReturn(user);

        assertThat(reader.read("u1")).isSameAs(user); // miss → 回源
        assertThat(reader.read("u1")).isSameAs(user); // hit → 缓存

        verify(redisUtil, times(1)).get(legacy("u1"));
    }

    /** 离线（null）不入缓存：每次都回源，避免刚上线用户被误判离线。 */
    @Test
    void readDoesNotCacheOfflineResult() {
        RouteRegistryReader reader = enabledReader();
        when(redisUtil.get(legacy("u2"))).thenReturn(null);

        assertThat(reader.read("u2")).isNull();
        assertThat(reader.read("u2")).isNull();

        verify(redisUtil, times(2)).get(legacy("u2"));
    }

    @Test
    void readReturnsNullForBlankUserWithoutHittingRedis() {
        RouteRegistryReader reader = enabledReader();

        assertThat(reader.read("")).isNull();
        assertThat(reader.read(null)).isNull();

        verify(redisUtil, never()).get(anyString());
    }

    // ==================== 批量：命中跳过 + 未命中合并 MGET ====================

    /** 已缓存的用户从缓存取，未命中的合并成一次 MGET；离线用户不出现在返回 Map。 */
    @Test
    void readAllReusesCachedAndMergesMissesIntoSingleMget() {
        RouteRegistryReader reader = enabledReader();
        IMRouteValue userA = online("broker-1");
        IMRouteValue userB = online("broker-2");
        when(redisUtil.get(legacy("u1"))).thenReturn(userA);
        // u1 预热进缓存；readAll 只应对未命中的 u2、u3 发一次 MGET
        when(redisUtil.batchGet(List.of(legacy("u2"), legacy("u3")))).thenReturn(Arrays.asList(userB, null));

        reader.read("u1"); // 预热
        Map<String, IMRouteValue> result = reader.readAll(List.of("u1", "u2", "u3"));

        assertThat(result).containsOnlyKeys("u1", "u2");
        assertThat(result.get("u1")).isSameAs(userA); // 来自缓存
        assertThat(result.get("u2")).isSameAs(userB); // 来自 MGET
        assertThat(result).doesNotContainKey("u3");   // 离线 → 不在 Map 中
        verify(redisUtil, times(1)).get(legacy("u1"));
        verify(redisUtil, times(1)).batchGet(List.of(legacy("u2"), legacy("u3")));
    }

    /** MGET 回来的在线结果应回填缓存，离线的不回填。 */
    @Test
    void readAllCachesOnlineResultsFromMget() {
        RouteRegistryReader reader = enabledReader();
        IMRouteValue userA = online("broker-1");
        when(redisUtil.batchGet(List.of(legacy("u1"), legacy("u2")))).thenReturn(Arrays.asList(userA, null));

        reader.readAll(List.of("u1", "u2"));
        // u1 已回填缓存：再读不打 Redis（get 从未被 stub/调用）
        assertThat(reader.read("u1")).isSameAs(userA);

        verify(redisUtil, never()).get(anyString());
        verify(redisUtil, times(1)).batchGet(List.of(legacy("u1"), legacy("u2")));
    }

    @Test
    void readAllReturnsEmptyForEmptyInputWithoutHittingRedis() {
        RouteRegistryReader reader = enabledReader();

        assertThat(reader.readAll(List.of())).isEmpty();
        assertThat(reader.readAll(null)).isEmpty();

        verify(redisUtil, never()).batchGet(anyList());
    }

    // ==================== 失效 ====================

    /** invalidate 后下一读必须回源取新路由。 */
    @Test
    void invalidateForcesReloadFromRedis() {
        RouteRegistryReader reader = enabledReader();
        IMRouteValue user = online("broker-1");
        when(redisUtil.get(legacy("u1"))).thenReturn(user);

        reader.read("u1");          // miss → 回源 + 缓存
        reader.read("u1");          // hit
        reader.invalidate("u1");    // 失效
        reader.read("u1");          // miss → 再次回源

        verify(redisUtil, times(2)).get(legacy("u1"));
    }

    // ==================== 关闭：直穿 Redis ====================

    @Test
    void disabledReaderAlwaysHitsRedisAndNeverCaches() {
        RouteRegistryReader reader = disabledReader();
        IMRouteValue user = online("broker-1");
        when(redisUtil.get(legacy("u1"))).thenReturn(user);

        assertThat(reader.isEnabled()).isFalse();
        assertThat(reader.read("u1")).isSameAs(user);
        assertThat(reader.read("u1")).isSameAs(user);
        reader.invalidate("u1"); // 关闭时为空操作，不抛

        verify(redisUtil, times(2)).get(legacy("u1")); // 无缓存：每次都打 Redis
    }

    // ==================== 存储灰度读模式 ====================

    /** HASH_FIRST 命中 Hash 桶：直接返回，不回退旧 String 键。 */
    @Test
    void hashFirstReadsBucketFieldAndDoesNotFallBackOnHit() {
        RouteRegistryReader reader = disabledReader(); // 关缓存，聚焦回源路径
        ReflectionTestUtils.setField(reader, "readMode", RouteReadMode.HASH_FIRST);
        IMRouteValue user = online("broker-1");
        when(redisUtil.hget(bucket("u1"), "u1")).thenReturn(user);

        assertThat(reader.read("u1")).isSameAs(user);

        verify(redisUtil, times(1)).hget(bucket("u1"), "u1");
        verify(redisUtil, never()).get(anyString());
    }

    /** HASH_FIRST 未命中 Hash：回退旧 String 键。 */
    @Test
    void hashFirstFallsBackToLegacyOnMiss() {
        RouteRegistryReader reader = disabledReader();
        ReflectionTestUtils.setField(reader, "readMode", RouteReadMode.HASH_FIRST);
        IMRouteValue legacyUser = online("broker-legacy");
        when(redisUtil.hget(bucket("u1"), "u1")).thenReturn(null);
        when(redisUtil.get(legacy("u1"))).thenReturn(legacyUser);

        assertThat(reader.read("u1")).isSameAs(legacyUser);

        verify(redisUtil, times(1)).hget(bucket("u1"), "u1");
        verify(redisUtil, times(1)).get(legacy("u1"));
    }

    /** HASH_ONLY 未命中：返回 null，绝不回退旧键。 */
    @Test
    void hashOnlyDoesNotFallBack() {
        RouteRegistryReader reader = disabledReader();
        ReflectionTestUtils.setField(reader, "readMode", RouteReadMode.HASH_ONLY);
        when(redisUtil.hget(bucket("u1"), "u1")).thenReturn(null);

        assertThat(reader.read("u1")).isNull();

        verify(redisUtil, never()).get(anyString());
    }

    /** HASH_FIRST 批量：按各用户 bucket 单次 pipeline HGET；Hash miss 的用户回退单次 MGET 旧键。 */
    @Test
    void hashFirstReadAllPipelinesHgetThenFallsBackMissesToMget() {
        RouteRegistryReader reader = disabledReader();
        ReflectionTestUtils.setField(reader, "readMode", RouteReadMode.HASH_FIRST);
        IMRouteValue userA = online("broker-1"); // u1 在 Hash 命中
        IMRouteValue userC = online("broker-3"); // u3 Hash miss，旧键命中
        // 一次 pipeline HGET：u1 命中、u2 离线、u3 Hash miss
        when(redisUtil.hgetPipelined(
                List.of(bucket("u1"), bucket("u2"), bucket("u3")),
                List.of("u1", "u2", "u3")))
                .thenReturn(Arrays.asList(userA, null, null));
        // 仅 u2、u3 回退 MGET 旧键：u2 仍离线，u3 命中
        when(redisUtil.batchGet(List.of(legacy("u2"), legacy("u3")))).thenReturn(Arrays.asList(null, userC));

        Map<String, IMRouteValue> result = reader.readAll(List.of("u1", "u2", "u3"));

        assertThat(result).containsOnlyKeys("u1", "u3");
        assertThat(result.get("u1")).isSameAs(userA);
        assertThat(result.get("u3")).isSameAs(userC);
        verify(redisUtil, times(1)).hgetPipelined(anyList(), anyList());
        verify(redisUtil, times(1)).batchGet(List.of(legacy("u2"), legacy("u3")));
    }
}
