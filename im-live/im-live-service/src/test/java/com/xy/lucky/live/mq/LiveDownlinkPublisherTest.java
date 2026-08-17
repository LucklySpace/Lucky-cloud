package com.xy.lucky.live.mq;

import com.xy.lucky.core.constants.RouteKeys;
import com.xy.lucky.core.enums.RouteReadMode;
import com.xy.lucky.core.model.IMRouteValue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link LiveDownlinkPublisher} 路由读取回归。<b>钉住此前的隐性缺陷</b>：注册表以类型化 WRAPPER_ARRAY 写入，
 * 必须走 {@code RedisTemplate<String,Object>}（GenericJackson）的 Object 路径读取，不能用 StringRedisTemplate 裸串 +
 * {@code parseObject(String,..)}（String 重载不认 WRAPPER_ARRAY，会恒判离线）。同时覆盖 read-mode 分桶/回退分派。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@SuppressWarnings({"unchecked", "rawtypes"})
class LiveDownlinkPublisherTest {

    @Mock
    private LiveBrokerPublisher liveBrokerPublisher;
    @Mock
    private RedisTemplate<String, Object> redisTemplate;
    @Mock
    private ValueOperations<String, Object> valueOps;
    @Mock
    private HashOperations hashOps;

    private LiveDownlinkPublisher publisher;

    private LiveDownlinkPublisher newPublisher(RouteReadMode mode) {
        LiveDownlinkPublisher p = new LiveDownlinkPublisher(liveBrokerPublisher, redisTemplate);
        ReflectionTestUtils.setField(p, "readMode", mode);
        return p;
    }

    private static IMRouteValue multiDevice() {
        Map<String, IMRouteValue.Driver> drivers = new HashMap<>();
        drivers.put("MOBILE", new IMRouteValue.Driver("android", "broker-1", "1"));
        drivers.put("DESKTOP", new IMRouteValue.Driver("mac", "broker-2", "2"));
        return new IMRouteValue().setDrivers(drivers);
    }

    /** STRING_ONLY：读旧键，投到该用户全部在线端 broker。 */
    @Test
    void stringOnlyReadsLegacyAndDeliversToEveryBroker() {
        publisher = newPublisher(RouteReadMode.STRING_ONLY);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get(RouteKeys.legacyStringKey("u1"))).thenReturn(multiDevice());

        boolean delivered = publisher.push(710, Map.of("k", "v"), "u1");

        assertThat(delivered).isTrue();
        verify(liveBrokerPublisher).publishDownlink(eq("broker-1"), anyString());
        verify(liveBrokerPublisher).publishDownlink(eq("broker-2"), anyString());
    }

    /** 离线：返回 false，不投递、不抛。 */
    @Test
    void offlineUserReturnsFalseWithoutPublishing() {
        publisher = newPublisher(RouteReadMode.STRING_ONLY);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get(RouteKeys.legacyStringKey("u1"))).thenReturn(null);

        assertThat(publisher.push(710, Map.of("k", "v"), "u1")).isFalse();
        verify(liveBrokerPublisher, never()).publishDownlink(anyString(), anyString());
    }

    /** HASH_FIRST 命中 Hash 桶：不回退旧键，正常投递。 */
    @Test
    void hashFirstReadsBucketField() {
        publisher = newPublisher(RouteReadMode.HASH_FIRST);
        when(redisTemplate.opsForHash()).thenReturn(hashOps);
        when(hashOps.get(RouteKeys.bucketKey("u1"), "u1")).thenReturn(multiDevice());

        boolean delivered = publisher.push(710, Map.of("k", "v"), "u1");

        assertThat(delivered).isTrue();
        verify(liveBrokerPublisher).publishDownlink(eq("broker-1"), anyString());
        verify(redisTemplate, never()).opsForValue();
    }

    /** HASH_FIRST 未命中 Hash：回退旧键。 */
    @Test
    void hashFirstFallsBackToLegacyOnMiss() {
        publisher = newPublisher(RouteReadMode.HASH_FIRST);
        when(redisTemplate.opsForHash()).thenReturn(hashOps);
        when(hashOps.get(RouteKeys.bucketKey("u1"), "u1")).thenReturn(null);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get(RouteKeys.legacyStringKey("u1"))).thenReturn(multiDevice());

        assertThat(publisher.push(710, Map.of("k", "v"), "u1")).isTrue();
        verify(liveBrokerPublisher).publishDownlink(eq("broker-2"), anyString());
    }
}
