package com.xy.lucky.connect.netty;

import com.xy.lucky.connect.config.properties.NettyProperties;
import io.netty.channel.DefaultChannelId;
import io.netty.channel.embedded.EmbeddedChannel;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link PerIpConnectionLimitHandler} 跟踪表回收与「开了哪个子项」解耦：
 * 仅开速率子项时条目也必须在连接关闭 / 窗口过期后回收，否则 distinct IP 触顶后所有新 IP 恒被拒。
 */
class PerIpConnectionLimitHandlerTest {

    /** 带可控来源 IP 的 EmbeddedChannel：先不注册以便设好地址，再 register 触发 channelActive。 */
    static final class IpChannel extends EmbeddedChannel {
        private final InetSocketAddress remote;

        IpChannel(String ip, PerIpConnectionLimitHandler handler) {
            super(DefaultChannelId.newInstance(), false, false, handler);
            this.remote = new InetSocketAddress(ip, 12345);
            try {
                register();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }

        @Override
        protected SocketAddress remoteAddress0() {
            return remote;
        }
    }

    private final AtomicLong clockSec = new AtomicLong(1_000L);

    private PerIpConnectionLimitHandler handler(int maxPerIp, int maxNewPerSec, int maxTrackedIps) {
        NettyProperties props = new NettyProperties();
        ReflectionTestUtils.setField(props, "perIpLimitEnabled", true);
        ReflectionTestUtils.setField(props, "maxConnectionsPerIp", maxPerIp);
        ReflectionTestUtils.setField(props, "maxNewConnectionsPerIpPerSecond", maxNewPerSec);
        ReflectionTestUtils.setField(props, "maxTrackedIps", maxTrackedIps);
        PerIpConnectionLimitHandler handler = new PerIpConnectionLimitHandler(props);
        ReflectionTestUtils.setField(handler, "secondsClock", (LongSupplier) clockSec::get);
        return handler;
    }

    /** 回归：只开速率子项（maxPerIp=0）时，连接关闭+窗口过期后条目应回收，新 IP 不该被 tracked-ips-overflow 拒绝。 */
    @Test
    void rateOnlyMode_recyclesEntries_soNewIpsAreNotRejectedForever() {
        PerIpConnectionLimitHandler h = handler(0, 5, 2);

        IpChannel a = new IpChannel("10.0.0.1", h);
        IpChannel b = new IpChannel("10.0.0.2", h);
        assertThat(a.isActive()).isTrue();
        assertThat(b.isActive()).isTrue();
        assertThat(h.getTrackedIps()).isEqualTo(2);

        a.close();
        b.close();
        a.runPendingTasks();
        b.runPendingTasks();
        // 同一秒内窗口尚未过期：条目仍在计数（连接秒断的速率攻击不能借关闭清零）
        assertThat(h.getTrackedIps()).isEqualTo(2);
        IpChannel cSameSecond = new IpChannel("10.0.0.3", h);
        assertThat(cSameSecond.isActive()).as("跟踪表满且无可回收条目 → 拒绝").isFalse();

        clockSec.incrementAndGet(); // 进入下一秒：窗口过期，触顶扫描应回收 a/b 的空闲条目
        IpChannel c = new IpChannel("10.0.0.4", h);
        assertThat(c.isActive()).as("空闲条目回收后新 IP 必须能进").isTrue();
        assertThat(h.getTrackedIps()).isEqualTo(1);
    }

    /** 并发子项关闭时也在 closeFuture 上回收：下一秒关闭的连接直接把条目移除。 */
    @Test
    void rateOnlyMode_closeAfterWindow_removesEntryOnCloseFuture() {
        PerIpConnectionLimitHandler h = handler(0, 5, 100);
        IpChannel a = new IpChannel("10.0.0.1", h);
        assertThat(h.getTrackedIps()).isEqualTo(1);

        clockSec.incrementAndGet();
        a.close();
        a.runPendingTasks();

        assertThat(h.getTrackedIps()).isZero();
    }

    /** 速率子项仍生效：同一秒同 IP 超过阈值的新建被拒。 */
    @Test
    void rateLimitStillEnforced() {
        PerIpConnectionLimitHandler h = handler(0, 2, 100);
        assertThat(new IpChannel("10.0.0.1", h).isActive()).isTrue();
        assertThat(new IpChannel("10.0.0.1", h).isActive()).isTrue();
        assertThat(new IpChannel("10.0.0.1", h).isActive()).as("第 3 个/秒超阈值").isFalse();
        assertThat(h.getRejectedConnections()).isEqualTo(1);
    }

    /** 并发子项：超限拒绝；关闭后回收（原有行为不变）。 */
    @Test
    void concurrentLimitStillEnforced_andRecycles() {
        PerIpConnectionLimitHandler h = handler(1, 0, 100);
        IpChannel a = new IpChannel("10.0.0.1", h);
        IpChannel a2 = new IpChannel("10.0.0.1", h);
        assertThat(a.isActive()).isTrue();
        assertThat(a2.isActive()).as("超过每 IP 并发上限").isFalse();

        a.close();
        a.runPendingTasks();
        assertThat(h.getTrackedIps()).as("并发归零且无速率窗口 → 立即回收").isZero();
    }
}
