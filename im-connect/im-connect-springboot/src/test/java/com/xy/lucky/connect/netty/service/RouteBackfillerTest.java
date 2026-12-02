package com.xy.lucky.connect.netty.service;

import com.xy.lucky.connect.channel.UserChannelMap;
import com.xy.lucky.connect.config.properties.NettyProperties;
import com.xy.lucky.connect.netty.AuthHandler;
import com.xy.lucky.connect.redis.UserRouteStore;
import com.xy.lucky.core.model.IMRouteValue;
import io.netty.channel.Channel;
import io.netty.channel.DefaultChannelId;
import io.netty.channel.embedded.EmbeddedChannel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link RouteBackfiller}：心跳发现 Hash 侧无路由字段 → 从本节点在线连接重建全部 driver 并 upsert；
 * loginTime 取连接上记录的登录时刻；本节点无该用户连接则不写；同用户在途合并；执行器满时放弃并计数。
 */
class RouteBackfillerTest {

    private static final String USER = "10001";
    private static final String BROKER = "broker-A";

    private RouteBackfiller backfiller;
    private UserChannelMap userChannelMap;
    private UserRouteStore routeStore;

    @BeforeEach
    void setUp() {
        backfiller = new RouteBackfiller();
        userChannelMap = mock(UserChannelMap.class);
        routeStore = mock(UserRouteStore.class);
        ReflectionTestUtils.setField(backfiller, "userChannelMap", userChannelMap);
        ReflectionTestUtils.setField(backfiller, "userRouteStore", routeStore);
        ReflectionTestUtils.setField(backfiller, "nettyProperties", new NettyProperties());
        ReflectionTestUtils.setField(backfiller, "brokerId", BROKER);
    }

    private static Channel channel(String deviceType, long loginAt) {
        Channel ch = new EmbeddedChannel(DefaultChannelId.newInstance());
        ch.attr(AuthHandler.USER_ID_ATTR).set(USER);
        ch.attr(AuthHandler.DEVICE_TYPE_ATTR).set(deviceType);
        if (loginAt > 0) {
            ConnectionHeartbeatState state = new ConnectionHeartbeatState(null, 0L);
            state.loginAtMillis(loginAt);
            ch.attr(AuthHandler.HEARTBEAT_STATE_ATTR).set(state);
        }
        return ch;
    }

    @Test
    void rebuildsAllLocalDrivers_withRecordedLoginTime() {
        when(userChannelMap.getChannelsByUser(USER))
                .thenReturn(List.of(channel("android", 1752000000000L), channel("mac", 0L)));

        backfiller.backfillAsync(USER);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, IMRouteValue.Driver>> drivers = ArgumentCaptor.forClass(Map.class);
        verify(routeStore).upsertDrivers(eq(USER), eq(BROKER), drivers.capture(), eq(120_000L));
        assertThat(drivers.getValue()).containsOnlyKeys("MOBILE", "DESKTOP");
        assertThat(drivers.getValue().get("MOBILE"))
                .isEqualTo(new IMRouteValue.Driver("android", BROKER, "1752000000000"));
        // 无登录时刻记录（旧连接/测试）时退化为回填时刻，但 driver 仍必须补齐
        assertThat(drivers.getValue().get("DESKTOP").deviceType()).isEqualTo("mac");
        assertThat(drivers.getValue().get("DESKTOP").brokerId()).isEqualTo(BROKER);
        assertThat(drivers.getValue().get("DESKTOP").loginTime()).isNotBlank();
        assertThat(backfiller.getBackfilled()).isEqualTo(1);
    }

    @Test
    void noLocalChannels_writesNothing() {
        when(userChannelMap.getChannelsByUser(USER)).thenReturn(List.of());

        backfiller.backfillAsync(USER);

        verify(routeStore, never()).upsertDrivers(anyString(), anyString(), anyMap(), anyLong());
        assertThat(backfiller.getBackfilled()).isZero();
    }

    @Test
    void sameUserInflight_isCoalescedIntoOneRun() {
        java.util.List<Runnable> queued = new java.util.ArrayList<>();
        Executor deferred = queued::add;
        ReflectionTestUtils.setField(backfiller, "executor", deferred);
        when(userChannelMap.getChannelsByUser(USER)).thenReturn(List.of(channel("web", 1L)));

        backfiller.backfillAsync(USER);
        backfiller.backfillAsync(USER); // 在途，合并
        assertThat(queued).hasSize(1);

        queued.get(0).run();
        verify(routeStore, times(1)).upsertDrivers(eq(USER), eq(BROKER), anyMap(), anyLong());

        backfiller.backfillAsync(USER); // 跑完后可再次触发
        assertThat(queued).hasSize(2);
    }

    @Test
    void executorFull_dropsAndCounts_thenAllowsRetry() {
        AtomicInteger submits = new AtomicInteger();
        Executor full = r -> {
            submits.incrementAndGet();
            throw new RejectedExecutionException("full");
        };
        ReflectionTestUtils.setField(backfiller, "executor", full);

        backfiller.backfillAsync(USER);
        backfiller.backfillAsync(USER); // 上次被拒后在途标记已回滚，可再次提交

        assertThat(submits.get()).isEqualTo(2);
        assertThat(backfiller.getRejected()).isEqualTo(2);
        verify(routeStore, never()).upsertDrivers(any(), any(), anyMap(), anyLong());
    }
}
