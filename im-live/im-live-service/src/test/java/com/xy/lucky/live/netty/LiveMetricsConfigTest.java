package com.xy.lucky.live.netty;

import com.xy.lucky.live.call.CallSessionManager;
import com.xy.lucky.live.room.CallRoomManager;
import io.micrometer.prometheusmetrics.PrometheusMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class LiveMetricsConfigTest {

    /** 注册表 scrape() 应产出合法 Prometheus 文本，含 JVM 与通话层自定义指标。 */
    @Test
    void scrapeExposesJvmAndCallMetrics() {
        CallSessionManager sessions = mock(CallSessionManager.class);
        when(sessions.activeSessionCount()).thenReturn(4);
        CallRoomManager rooms = mock(CallRoomManager.class);
        when(rooms.activeRoomCount()).thenReturn(2);
        @SuppressWarnings("unchecked")
        ObjectProvider<CallSessionManager> sessionProvider = mock(ObjectProvider.class);
        when(sessionProvider.getIfAvailable()).thenReturn(sessions);
        @SuppressWarnings("unchecked")
        ObjectProvider<CallRoomManager> roomProvider = mock(ObjectProvider.class);
        when(roomProvider.getIfAvailable()).thenReturn(rooms);

        PrometheusMeterRegistry registry = new LiveMetricsConfig()
                .liveMeterRegistry(sessionProvider, roomProvider, "im-live");
        try {
            String scrape = registry.scrape();
            assertThat(scrape)
                    .contains("im_live_call_sessions_active")
                    .contains("im_live_call_rooms_active")
                    .contains("jvm_memory_used_bytes")
                    .contains("application=\"im-live\"");
        } finally {
            registry.close();
        }
    }
}
