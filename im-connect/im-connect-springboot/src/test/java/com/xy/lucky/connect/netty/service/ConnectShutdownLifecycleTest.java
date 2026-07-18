package com.xy.lucky.connect.netty.service;

import com.xy.lucky.connect.netty.service.tcp.TCPSocketTemplate;
import com.xy.lucky.connect.netty.service.websocket.WebSocketTemplate;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ConnectShutdownLifecycleTest {

    @Test
    void shouldStopNetworkAndBackgroundWorkBeforeInfrastructure() throws Exception {
        WebSocketTemplate websocket = mock(WebSocketTemplate.class);
        TCPSocketTemplate tcp = mock(TCPSocketTemplate.class);
        RouteHeartbeatBatcher batcher = mock(RouteHeartbeatBatcher.class);
        ExecutorService cleanupExecutor = mock(ExecutorService.class);
        when(cleanupExecutor.awaitTermination(15L, TimeUnit.SECONDS)).thenReturn(true);

        ConnectShutdownLifecycle lifecycle =
                new ConnectShutdownLifecycle(websocket, tcp, batcher, cleanupExecutor);
        lifecycle.start();
        assertTrue(lifecycle.isRunning());

        lifecycle.stop();

        assertFalse(lifecycle.isRunning());
        assertEquals(Integer.MAX_VALUE, lifecycle.getPhase());
        InOrder order = inOrder(websocket, tcp, batcher, cleanupExecutor);
        order.verify(websocket).shutdown();
        order.verify(tcp).shutdown();
        order.verify(batcher).stop();
        order.verify(cleanupExecutor).shutdown();
        order.verify(cleanupExecutor).awaitTermination(15L, TimeUnit.SECONDS);
    }
}
