package com.xy.lucky.connect.netty.service;

import com.xy.lucky.connect.channel.UserChannelMap;
import com.xy.lucky.connect.config.properties.NettyProperties;
import com.xy.lucky.connect.redis.UserRouteStore;
import com.xy.lucky.connect.utils.JacksonUtil;
import com.xy.lucky.core.constants.IMConstant;
import com.xy.lucky.core.enums.IMDeviceType;
import com.xy.lucky.core.model.IMRegisterUser;
import io.netty.channel.Channel;
import io.netty.channel.DefaultChannelId;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.util.AttributeKey;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.when;

/**
 * {@link ChannelCleanupHelper} 的 Redis 路由清理（按分组精细化）单元测试。
 * <p>覆盖三条分支：用户全部离线整键删除 / 同分组仍在线（顶替登录）不动 / 分组离线但他端在线仅剔除本分组 driver。
 */
class ChannelCleanupHelperTest {

    private static final String BROKER = "broker-A";
    private static final String USER = "10001";
    private static final String ROUTE_KEY = IMConstant.USER_CACHE_PREFIX + USER;

    private ChannelCleanupHelper helper;
    private UserChannelMap userChannelMap;
    private UserRouteStore routeStore;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        helper = new ChannelCleanupHelper();
        userChannelMap = mock(UserChannelMap.class);
        // CAS 写入取代了「锁 + GET + PTTL + SET/DEL」；默认放行，冲突场景在专门用例里单独构造
        routeStore = mock(UserRouteStore.class);
        when(routeStore.compareAndSet(anyString(), anyString(), anyString(), anyLong())).thenReturn(true);

        NettyProperties props = new NettyProperties(); // heartBeatTime=30000, timeout=5000 → 兜底 TTL=35s

        ReflectionTestUtils.setField(helper, "userChannelMap", userChannelMap);
        ReflectionTestUtils.setField(helper, "userRouteStore", routeStore);
        ReflectionTestUtils.setField(helper, "nettyProperties", props);
        ReflectionTestUtils.setField(helper, "brokerId", BROKER);
    }

    /** 构造带 userId / deviceType 标签的确定性连接。 */
    private Channel channel(String deviceType) {
        Channel ch = new EmbeddedChannel(DefaultChannelId.newInstance());
        ch.attr(AttributeKey.<String>valueOf(IMConstant.IM_USER)).set(USER);
        ch.attr(AttributeKey.<String>valueOf(IMConstant.IM_DEVICE_TYPE)).set(deviceType);
        return ch;
    }

    /** 全部 driver 都在本 Broker 上。 */
    private String registerJson(String... groupNames) {
        return registerJsonOnBroker(BROKER, groupNames);
    }

    /** 指定这些 driver 所在的 Broker（用于跨节点多端场景）。 */
    private String registerJsonOnBroker(String driverBroker, String... groupNames) {
        Map<String, IMRegisterUser.Driver> drivers = new HashMap<>();
        for (String g : groupNames) {
            drivers.put(g, new IMRegisterUser.Driver("req-" + g, g.toLowerCase(), driverBroker, "1"));
        }
        IMRegisterUser u = new IMRegisterUser().setUserId(USER).setBrokerId(BROKER).setDrivers(drivers);
        return JacksonUtil.toJSONString(u);
    }

    @Test
    void 末个driver剔除后_整键删除() {
        when(userChannelMap.getChannelsByUser(USER)).thenReturn(List.of());
        when(userChannelMap.getChannel(eq(USER), any(IMDeviceType.class))).thenReturn(null);
        when(routeStore.get(ROUTE_KEY)).thenReturn(registerJson("MOBILE"));

        helper.cleanup(channel("android"), "test", false);

        verify(routeStore).compareAndSet(eq(ROUTE_KEY), anyString(), eq(UserRouteStore.DELETE), anyLong());
        verify(routeStore, never()).compareAndSet(anyString(), anyString(), argThat(v -> !UserRouteStore.DELETE.equals(v)), anyLong());
    }

    /**
     * 跨节点多端：手机连本节点、电脑连别的节点。手机断开时绝不能整键删除，
     * 否则会把仍在线的电脑端路由一并抹掉（本节点视角下 getChannelsByUser 为空）。
     */
    @Test
    void 跨节点多端_本端断开_不动他节点driver() {
        when(userChannelMap.getChannelsByUser(USER)).thenReturn(List.of());
        when(userChannelMap.getChannel(eq(USER), any(IMDeviceType.class))).thenReturn(null);
        // DESKTOP 的 driver 属于另一个 Broker
        Map<String, IMRegisterUser.Driver> drivers = new HashMap<>();
        drivers.put("MOBILE", new IMRegisterUser.Driver("req-m", "android", BROKER, "1"));
        drivers.put("DESKTOP", new IMRegisterUser.Driver("req-d", "windows", "other-broker", "1"));
        String json = JacksonUtil.toJSONString(
                new IMRegisterUser().setUserId(USER).setBrokerId(BROKER).setDrivers(drivers));
        when(routeStore.get(ROUTE_KEY)).thenReturn(json);

        helper.cleanup(channel("android"), "test", false); // android → MOBILE

        verify(routeStore, never()).compareAndSet(anyString(), anyString(), eq(UserRouteStore.DELETE), anyLong());
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(routeStore).compareAndSet(eq(ROUTE_KEY), anyString(), body.capture(), anyLong());
        IMRegisterUser written = JacksonUtil.parseObject(body.getValue(), IMRegisterUser.class);
        assertThat(written.getDrivers()).doesNotContainKey("MOBILE");
        assertThat(written.getDrivers()).containsKey("DESKTOP"); // 他节点的端保住了
        assertThat(written.getBrokerId()).isEqualTo("other-broker"); // 兼容字段改指存活节点
    }

    /** 断开端的 driver 属于其他 Broker（该端连在别处）→ 完全不动。 */
    @Test
    void 断开端driver属于他节点_跳过清理() {
        when(userChannelMap.getChannelsByUser(USER)).thenReturn(List.of());
        when(userChannelMap.getChannel(eq(USER), any(IMDeviceType.class))).thenReturn(null);
        when(routeStore.get(ROUTE_KEY)).thenReturn(registerJsonOnBroker("other-broker", "MOBILE"));

        helper.cleanup(channel("android"), "test", false);

        verify(routeStore, never()).compareAndSet(anyString(), anyString(), eq(UserRouteStore.DELETE), anyLong());
        verify(routeStore, never()).compareAndSet(anyString(), anyString(), argThat(v -> !UserRouteStore.DELETE.equals(v)), anyLong());
    }

    @Test
    void 同分组仍在线_顶替登录_不动Redis() {
        // 该分组仍有活跃连接（新连接已在 map 中）
        when(userChannelMap.getChannelsByUser(USER)).thenReturn(List.of(new EmbeddedChannel()));
        when(userChannelMap.getChannel(eq(USER), any(IMDeviceType.class))).thenReturn(new EmbeddedChannel());
        when(routeStore.get(ROUTE_KEY)).thenReturn(registerJson("MOBILE"));

        helper.cleanup(channel("android"), "test", false);

        verify(routeStore, never()).compareAndSet(anyString(), anyString(), eq(UserRouteStore.DELETE), anyLong());
        verify(routeStore, never()).compareAndSet(anyString(), anyString(), argThat(v -> !UserRouteStore.DELETE.equals(v)), anyLong());
    }

    @Test
    void 本分组离线_他端在线_仅剔除本分组driver并保留TTL() {
        // 用户仍在线（DESKTOP），但断开端 MOBILE 分组已无连接
        when(userChannelMap.getChannelsByUser(USER)).thenReturn(List.of(new EmbeddedChannel()));
        when(userChannelMap.getChannel(eq(USER), any(IMDeviceType.class))).thenReturn(null);
        when(routeStore.get(ROUTE_KEY)).thenReturn(registerJson("MOBILE", "DESKTOP"));

        helper.cleanup(channel("android"), "test", false); // android → MOBILE

        verify(routeStore, never()).compareAndSet(anyString(), anyString(), eq(UserRouteStore.DELETE), anyLong());
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Long> fallbackTtlMillis = ArgumentCaptor.forClass(Long.class);
        verify(routeStore).compareAndSet(eq(ROUTE_KEY), anyString(), body.capture(), fallbackTtlMillis.capture());

        IMRegisterUser written = JacksonUtil.parseObject(body.getValue(), IMRegisterUser.class);
        assertThat(written.getDrivers()).containsKey("DESKTOP");
        assertThat(written.getDrivers()).doesNotContainKey("MOBILE");
        // 原剩余 TTL 的保留已下沉到 Lua 脚本内的 PTTL（见 UserRouteStore）；
        // Java 侧只负责传兜底值，取不到有效 TTL 时才会用到它
        assertThat(fallbackTtlMillis.getValue()).isEqualTo(120_000L); // routeTtlSeconds 默认 120s
    }

    @Test
    void 剔除末个分组driver后_删除整键() {
        when(userChannelMap.getChannelsByUser(USER)).thenReturn(List.of(new EmbeddedChannel()));
        when(userChannelMap.getChannel(eq(USER), any(IMDeviceType.class))).thenReturn(null);
        // Redis 仅剩 MOBILE 一个 driver，而本次断开的正是 MOBILE
        when(routeStore.get(ROUTE_KEY)).thenReturn(registerJson("MOBILE"));

        helper.cleanup(channel("android"), "test", false);

        verify(routeStore).compareAndSet(eq(ROUTE_KEY), anyString(), eq(UserRouteStore.DELETE), anyLong());
        verify(routeStore, never()).compareAndSet(anyString(), anyString(), argThat(v -> !UserRouteStore.DELETE.equals(v)), anyLong());
    }

    @Test
    void 重复清理同一连接_内存与Redis都只执行一次() {
        when(userChannelMap.getChannelsByUser(USER)).thenReturn(List.of());
        when(routeStore.get(ROUTE_KEY)).thenReturn(registerJson("MOBILE"));
        Channel channel = channel("android");

        helper.cleanup(channel, "timeout", false);
        helper.cleanup(channel, "handlerRemoved", false);

        verify(userChannelMap, times(1)).removeByChannel(channel);
        verify(routeStore, times(1)).get(ROUTE_KEY);
        verify(routeStore, times(1)).compareAndSet(eq(ROUTE_KEY), anyString(), eq(UserRouteStore.DELETE), anyLong());
    }

    @Test
    void Redis清理排队时_连接清理路径不执行RedisIO() {
        java.util.concurrent.atomic.AtomicReference<Runnable> queued = new java.util.concurrent.atomic.AtomicReference<>();
        Executor deferred = queued::set;
        ReflectionTestUtils.setField(helper, "routeCleanupExecutor", deferred);
        when(userChannelMap.getChannelsByUser(USER)).thenReturn(List.of());
        when(routeStore.get(ROUTE_KEY)).thenReturn(registerJson("MOBILE"));
        Channel channel = channel("android");

        helper.cleanup(channel, "test", false);

        verify(userChannelMap).removeByChannel(channel);
        verify(routeStore, never()).get(anyString());
        assertThat(queued.get()).isNotNull();

        queued.get().run();
        verify(routeStore).get(ROUTE_KEY);
    }
}
