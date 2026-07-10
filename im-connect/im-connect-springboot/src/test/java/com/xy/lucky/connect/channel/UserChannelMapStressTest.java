package com.xy.lucky.connect.channel;

import com.xy.lucky.connect.config.properties.NettyProperties;
import com.xy.lucky.core.enums.IMDeviceType;
import io.netty.channel.Channel;
import io.netty.channel.DefaultChannelId;
import io.netty.channel.embedded.EmbeddedChannel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link UserChannelMap} 并发压力测试。
 * <p>
 * 连接注册表是每次 连接/断开/推送 都要触达的共享结构，是高并发下的头号竞争点。
 * 本测试用多线程对固定用户池做高强度 churn（add/get/remove/统计），目标：
 * <ul>
 *   <li>正确性：并发下不抛异常、compute 原子化不产生孤儿映射；</li>
 *   <li>无泄漏：全部连接关闭后注册表清空（用户键与连接数均归零）；</li>
 *   <li>吞吐：报告每秒操作数，作为回归基线。</li>
 * </ul>
 * 注：用 EmbeddedChannel 作真实 Channel（含真实 attr / closeFuture / writeAndFlush），
 * 仅对<b>注册表</b>做并发 churn；不跨线程并发写同一 Channel，避免 EmbeddedChannel 自身的单线程约束。
 */
class UserChannelMapStressTest {

    private static final int USERS = 1_000;
    private static final int THREADS = 32;
    private static final int OPS_PER_THREAD = 20_000;
    private static final IMDeviceType[] DEVICES = {IMDeviceType.ANDROID, IMDeviceType.MAC, IMDeviceType.WEB};

    private UserChannelMap userChannelMap;

    @BeforeEach
    void setUp() {
        userChannelMap = new UserChannelMap();
        NettyProperties props = new NettyProperties();
        // 多端并存：每个用户可同时持有 MOBILE/DESKTOP/WEB 三组，放大注册表条目与竞争
        ReflectionTestUtils.setField(props, "multiDeviceEnabled", true);
        ReflectionTestUtils.setField(userChannelMap, "nettyProperties", props);
    }

    @Test
    @Timeout(60)
    void concurrentChurn_isConsistent_andLeakFree() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(THREADS);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(THREADS);
        AtomicReference<Throwable> firstError = new AtomicReference<>();
        AtomicLong totalOps = new AtomicLong();

        for (int t = 0; t < THREADS; t++) {
            pool.execute(() -> {
                try {
                    start.await();
                    ThreadLocalRandom rnd = ThreadLocalRandom.current();
                    long ops = 0;
                    for (int i = 0; i < OPS_PER_THREAD; i++) {
                        String userId = "u" + rnd.nextInt(USERS);
                        IMDeviceType device = DEVICES[rnd.nextInt(DEVICES.length)];
                        int action = rnd.nextInt(100);
                        if (action < 55) {
                            // 55% 连接：新建通道并绑定（可能触发同组/多端互斥踢人）
                            Channel ch = new EmbeddedChannel(DefaultChannelId.newInstance());
                            userChannelMap.addChannel(userId, ch, device);
                        } else if (action < 80) {
                            // 25% 读：查询在线通道 / 统计
                            userChannelMap.getChannelsByUser(userId);
                            userChannelMap.getChannel(userId, device);
                        } else if (action < 95) {
                            // 15% 断开：移除并关闭
                            userChannelMap.removeChannel(userId, device.getType(), true);
                        } else {
                            // 5% 全局统计（并发读一致性）
                            userChannelMap.getOnlineUserCount();
                            userChannelMap.getTotalConnectionCount();
                        }
                        ops++;
                    }
                    totalOps.addAndGet(ops);
                } catch (Throwable e) {
                    firstError.compareAndSet(null, e);
                } finally {
                    done.countDown();
                }
            });
        }

        long t0 = System.nanoTime();
        start.countDown();
        boolean finished = done.await(50, TimeUnit.SECONDS);
        long elapsedMs = (System.nanoTime() - t0) / 1_000_000;
        pool.shutdownNow();

        assertThat(finished).as("所有压测线程应在超时内完成").isTrue();
        assertThat(firstError.get()).as("并发过程中不应抛出异常").isNull();

        // 收口：串行移除所有 用户×设备组 当前通道（compute 保证 churn 中每个通道仅由一个线程关闭，
        // 故此处只需排空注册表当前占用的连接；若存在孤儿映射，下面的计数断言会暴露）
        for (int u = 0; u < USERS; u++) {
            String userId = "u" + u;
            for (IMDeviceType device : DEVICES) {
                userChannelMap.removeChannel(userId, device.getType(), true);
            }
        }

        // 无泄漏不变量：注册表应被完全清空，无孤儿用户键 / 悬挂连接
        assertThat(userChannelMap.getTotalConnectionCount())
                .as("关闭全部通道后总连接数应归零(无孤儿映射)").isZero();
        assertThat(userChannelMap.getOnlineUserCount())
                .as("关闭全部通道后在线用户数应归零").isZero();

        long ops = totalOps.get();
        double opsPerSec = elapsedMs > 0 ? ops * 1000.0 / elapsedMs : ops;
        System.out.printf("[UserChannelMap 压测] 线程=%d 用户=%d 总操作=%,d 耗时=%,dms 吞吐≈%,.0f ops/s%n",
                THREADS, USERS, ops, elapsedMs, opsPerSec);
    }
}
