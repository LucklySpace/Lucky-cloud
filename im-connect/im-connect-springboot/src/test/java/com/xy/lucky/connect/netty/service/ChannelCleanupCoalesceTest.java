package com.xy.lucky.connect.netty.service;

import com.xy.lucky.connect.channel.UserChannelMap;
import com.xy.lucky.connect.config.properties.NettyProperties;
import com.xy.lucky.connect.redis.UserRouteStore;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 清理请求合并的行为验证。
 *
 * <p>重点不是"合并了多少"，而是<b>合并不丢意图</b>——在途任务已读过状态后到达的新意图，
 * 必须触发再跑一轮，否则会留下直到 TTL 才消失的僵尸路由。</p>
 */
class ChannelCleanupCoalesceTest {

    private ChannelCleanupHelper newHelper(Executor executor, Runnable onCleanup) {
        ChannelCleanupHelper helper = new ChannelCleanupHelper() {
            @Override
            public void cleanupRouteAsync(String userId, String deviceType) {
                super.cleanupRouteAsync(userId, deviceType);
            }
        };
        UserRouteStore store = mock(UserRouteStore.class);
        // 让清理逻辑在读到空注册表时立刻返回，把测试聚焦在合并语义上
        when(store.get(org.mockito.ArgumentMatchers.anyString())).thenAnswer(invocation -> {
            onCleanup.run();
            return null;
        });
        ReflectionTestUtils.setField(helper, "userRouteStore", store);
        ReflectionTestUtils.setField(helper, "userChannelMap", mock(UserChannelMap.class));
        ReflectionTestUtils.setField(helper, "nettyProperties", new NettyProperties());
        ReflectionTestUtils.setField(helper, "deviceChangeNotifier", mock(DeviceChangeNotifier.class));
        ReflectionTestUtils.setField(helper, "routeCleanupExecutor", executor);
        ReflectionTestUtils.setField(helper, "brokerId", "broker-1");
        return helper;
    }

    @Test
    @DisplayName("同键重复提交被合并为一次排队")
    void coalescesRepeatedSubmissions() throws Exception {
        // 单线程执行器：第一个任务占住线程，后续提交只能进入合并路径
        ExecutorService executor = Executors.newSingleThreadExecutor();
        CountDownLatch release = new CountDownLatch(1);
        AtomicInteger executions = new AtomicInteger();

        ChannelCleanupHelper helper = newHelper(executor, () -> {
            executions.incrementAndGet();
            try {
                release.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });

        helper.cleanupRouteAsync("u1", "WEB");
        // 等第一个任务确实进入执行体，确保后续提交走的是"已有在途"分支
        for (int i = 0; i < 100 && executions.get() == 0; i++) {
            Thread.sleep(10);
        }
        for (int i = 0; i < 50; i++) {
            helper.cleanupRouteAsync("u1", "WEB");
        }

        assertThat(helper.getCoalescedRouteCleanups()).isGreaterThan(0);
        release.countDown();
        executor.shutdown();
        assertThat(executor.awaitTermination(5, TimeUnit.SECONDS)).isTrue();

        // 50 次重复提交被折叠：远少于 51 次执行，但至少再跑一轮（脏标记）
        assertThat(executions.get()).isGreaterThanOrEqualTo(2).isLessThan(51);
        assertThat(helper.getPendingCleanupCount()).isZero();
    }

    @Test
    @DisplayName("在途期间到达的新意图不会丢失——收尾时必定再执行一轮")
    void doesNotLoseIntentArrivingDuringExecution() throws Exception {
        ExecutorService executor = Executors.newSingleThreadExecutor();
        AtomicInteger executions = new AtomicInteger();
        CountDownLatch firstStarted = new CountDownLatch(1);
        CountDownLatch submitted = new CountDownLatch(1);

        ChannelCleanupHelper helper = newHelper(executor, () -> {
            if (executions.incrementAndGet() == 1) {
                firstStarted.countDown();
                try {
                    // 第一轮阻塞，期间外部提交新意图
                    submitted.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        });

        helper.cleanupRouteAsync("u2", "WEB");
        assertThat(firstStarted.await(5, TimeUnit.SECONDS)).isTrue();
        helper.cleanupRouteAsync("u2", "WEB"); // 在途期间到达
        submitted.countDown();

        executor.shutdown();
        assertThat(executor.awaitTermination(5, TimeUnit.SECONDS)).isTrue();

        // 关键断言：第二次意图必须被执行，而不是被"已有在途"吞掉
        assertThat(executions.get()).isEqualTo(2);
        assertThat(helper.getPendingCleanupCount()).isZero();
    }

    @Test
    @DisplayName("不同设备分组互不合并")
    void doesNotCoalesceAcrossDeviceGroups() throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(4);
        ConcurrentLinkedQueue<String> seen = new ConcurrentLinkedQueue<>();
        AtomicInteger executions = new AtomicInteger();
        ChannelCleanupHelper helper = newHelper(executor, () -> {
            executions.incrementAndGet();
            seen.add("x");
        });

        // 必须取三个分属 MOBILE/DESKTOP/WEB 的真实设备类型；非法值会回落到 WEB 组而被正确合并
        for (String device : List.of("web", "android", "mac")) {
            helper.cleanupRouteAsync("u3", device);
        }

        executor.shutdown();
        assertThat(executor.awaitTermination(5, TimeUnit.SECONDS)).isTrue();
        // 三个不同分组各自独立执行，不能相互吞掉
        assertThat(executions.get()).isEqualTo(3);
    }

    @Test
    @DisplayName("提交被拒时占位必须回滚，否则该键永久卡死")
    void releasesSlotWhenRejected() {
        Executor rejecting = task -> {
            throw new java.util.concurrent.RejectedExecutionException("queue full");
        };
        ChannelCleanupHelper helper = newHelper(rejecting, () -> { });

        helper.cleanupRouteAsync("u4", "WEB");
        assertThat(helper.getPendingCleanupCount()).isZero();
        assertThat(helper.getRejectedRouteCleanups()).isGreaterThan(0);

        // 回滚后同键仍能再次提交（若未回滚，这次会被误判为"已有在途"）
        helper.cleanupRouteAsync("u4", "WEB");
        assertThat(helper.getRejectedRouteCleanups()).isGreaterThanOrEqualTo(2);
    }
}
