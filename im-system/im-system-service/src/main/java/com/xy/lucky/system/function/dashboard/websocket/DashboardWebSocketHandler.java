package com.xy.lucky.system.function.dashboard.websocket;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import com.xy.lucky.system.function.dashboard.dto.DashboardOverviewVo;
import com.xy.lucky.system.function.dashboard.service.DashboardAdminService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Component
@RequiredArgsConstructor
public class DashboardWebSocketHandler extends TextWebSocketHandler {

    private final DashboardAdminService dashboardAdminService;
    private final ObjectMapper objectMapper;
    private final Set<WebSocketSession> sessions = ConcurrentHashMap.newKeySet();

    @Value("${lucky.im.system.dashboard.websocket-enabled:true}")
    private boolean websocketEnabled;

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        sessions.add(session);
        sendSnapshot(session);
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        if ("refresh".equalsIgnoreCase(message.getPayload()) || "ping".equalsIgnoreCase(message.getPayload())) {
            sendSnapshot(session);
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        sessions.remove(session);
    }

    @Scheduled(fixedDelayString = "${lucky.im.system.dashboard.websocket-interval:5000}")
    public void broadcastSnapshot() {
        if (!websocketEnabled || sessions.isEmpty()) {
            return;
        }
        DashboardOverviewVo overview = dashboardAdminService.overview();
        String payload = payload(overview);
        sessions.removeIf(session -> !send(session, payload));
    }

    private void sendSnapshot(WebSocketSession session) {
        if (!websocketEnabled || !session.isOpen()) {
            return;
        }
        send(session, payload(dashboardAdminService.overview()));
    }

    private String payload(DashboardOverviewVo overview) {
        try {
            return objectMapper.writeValueAsString(Map.of(
                    "type", "dashboard.overview",
                    "timestamp", Instant.now().toString(),
                    "data", overview
            ));
        } catch (JacksonException e) {
            throw new IllegalStateException("序列化首页实时统计失败", e);
        }
    }

    private boolean send(WebSocketSession session, String payload) {
        try {
            if (!session.isOpen()) {
                return false;
            }
            synchronized (session) {
                session.sendMessage(new TextMessage(payload));
            }
            return true;
        } catch (Exception e) {
            log.warn("推送首页实时统计失败: event=dashboard.websocket action=push status=failed sessionId={} payloadSize={} reason={}",
                    session.getId(), payload == null ? 0 : payload.length(), e.getMessage(), e);
            return false;
        }
    }
}
