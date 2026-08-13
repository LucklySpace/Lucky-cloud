package com.xy.lucky.connect.config;

import com.xy.lucky.connect.netty.ConnectionLimitHandler;
import com.xy.lucky.connect.netty.service.HeartbeatTimeoutWheel;
import com.xy.lucky.connect.netty.service.RouteHeartbeatBatcher;
import io.micrometer.prometheusmetrics.PrometheusMeterRegistry;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ConnectMetricsConfigTest {

    /** 注册表 scrape() 应产出合法 Prometheus 文本，含 JVM 与连接层自定义指标。 */
    @Test
    void scrapeExposesJvmAndConnectionMetrics() {
        ConnectionLimitHandler limit = mock(ConnectionLimitHandler.class);
        when(limit.getCurrentConnections()).thenReturn(5);
        when(limit.getRejectedConnections()).thenReturn(2L);
        HeartbeatTimeoutWheel wheel = mock(HeartbeatTimeoutWheel.class);
        when(wheel.getTrackedConnections()).thenReturn(3L);
        RouteHeartbeatBatcher batcher = mock(RouteHeartbeatBatcher.class);
        when(batcher.getQueueSize()).thenReturn(0);

        ConnectMetricsConfig config = new ConnectMetricsConfig();
        PrometheusMeterRegistry registry = config.connectMeterRegistry("im-connect", "broker-1");
        config.connectRuntimeMetrics(registry, limit, wheel, batcher).afterSingletonsInstantiated();
        try {
            String scrape = registry.scrape();
            assertThat(scrape)
                    .contains("im_connect_connections_raw")
                    .contains("im_connect_connections_node")
                    .contains("im_connect_heartbeat_tracked")
                    .contains("jvm_memory_used_bytes")
                    .contains("application=\"im-connect\"");
        } finally {
            registry.close();
        }
    }
}
