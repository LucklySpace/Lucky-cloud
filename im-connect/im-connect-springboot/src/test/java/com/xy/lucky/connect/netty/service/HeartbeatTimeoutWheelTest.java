package com.xy.lucky.connect.netty.service;

import com.xy.lucky.connect.config.properties.NettyProperties;
import io.netty.channel.embedded.EmbeddedChannel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

class HeartbeatTimeoutWheelTest {

    private HeartbeatTimeoutWheel wheel;

    @AfterEach
    void tearDown() {
        if (wheel != null) {
            wheel.shutdown();
        }
    }

    @Test
    void renewReusesOneStateAndOneScheduledEntry() {
        NettyProperties properties = new NettyProperties();
        ReflectionTestUtils.setField(properties, "heartBeatTime", 60_000);
        wheel = new HeartbeatTimeoutWheel(properties, mock(ChannelCleanupHelper.class));
        wheel.start();
        EmbeddedChannel channel = new EmbeddedChannel();

        wheel.register(channel);
        wheel.register(channel);
        for (int i = 0; i < 200_000; i++) {
            wheel.renew(channel);
        }

        assertThat(wheel.getTrackedConnections()).isEqualTo(1L);
        assertThat(wheel.getPendingTaskCount()).isEqualTo(1);

        channel.close();
        channel.runPendingTasks();
        assertThat(wheel.getTrackedConnections()).isZero();
    }

    @Test
    void expiredConnectionIsDispatchedBackToItsEventLoop() throws Exception {
        NettyProperties properties = new NettyProperties();
        ReflectionTestUtils.setField(properties, "heartBeatTime", 200);
        ChannelCleanupHelper cleanup = mock(ChannelCleanupHelper.class);
        wheel = new HeartbeatTimeoutWheel(properties, cleanup);
        wheel.start();
        EmbeddedChannel channel = new EmbeddedChannel();

        wheel.register(channel);
        long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(2);
        while (System.nanoTime() < deadline) {
            Thread.sleep(20L);
            channel.runPendingTasks();
        }

        verify(cleanup, timeout(500)).cleanup(eq(channel), eq("heartbeat_timeout_wheel"), eq(true));
    }
}
