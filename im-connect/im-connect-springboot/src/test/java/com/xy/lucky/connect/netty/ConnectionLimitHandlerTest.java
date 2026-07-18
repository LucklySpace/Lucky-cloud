package com.xy.lucky.connect.netty;

import com.xy.lucky.connect.config.properties.NettyProperties;
import io.netty.channel.embedded.EmbeddedChannel;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link ConnectionLimitHandler} 过载保护测试：超过上限的新连接被拒绝关闭，计数增减配平。
 */
class ConnectionLimitHandlerTest {

    private ConnectionLimitHandler handler(int max) {
        NettyProperties props = new NettyProperties();
        ReflectionTestUtils.setField(props, "maxConnections", max);
        return new ConnectionLimitHandler(props);
    }

    @Test
    void rejectsConnectionsOverLimit() {
        ConnectionLimitHandler h = handler(2);

        EmbeddedChannel c1 = new EmbeddedChannel(h); // active → 1
        EmbeddedChannel c2 = new EmbeddedChannel(h); // active → 2
        EmbeddedChannel c3 = new EmbeddedChannel(h); // 3 > 2 → 拒绝并关闭 → closeFuture -1 → 回到 2
        c3.runPendingTasks();

        assertThat(c1.isActive()).isTrue();
        assertThat(c2.isActive()).isTrue();
        assertThat(c3.isActive()).as("超限连接应被拒绝关闭").isFalse();
        assertThat(h.getCurrentConnections()).as("计数应回到上限值").isEqualTo(2);
        assertThat(c1.pipeline().context(h)).as("连接建立后限流 context 应释放").isNull();
    }

    @Test
    void countDecrementsOnClose() {
        ConnectionLimitHandler h = handler(10);
        EmbeddedChannel c1 = new EmbeddedChannel(h);
        EmbeddedChannel c2 = new EmbeddedChannel(h);
        assertThat(h.getCurrentConnections()).isEqualTo(2);

        c1.close();
        c1.runPendingTasks();
        assertThat(h.getCurrentConnections()).isEqualTo(1);
    }

    @Test
    void zeroMeansUnlimited() {
        ConnectionLimitHandler h = handler(0);
        EmbeddedChannel c1 = new EmbeddedChannel(h);
        EmbeddedChannel c2 = new EmbeddedChannel(h);
        EmbeddedChannel c3 = new EmbeddedChannel(h);

        assertThat(c1.isActive()).isTrue();
        assertThat(c2.isActive()).isTrue();
        assertThat(c3.isActive()).isTrue();
        assertThat(h.getCurrentConnections()).isEqualTo(3);
    }
}
