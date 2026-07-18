package com.xy.lucky.system.function.dashboard.websocket;

import com.xy.lucky.system.framework.auth.JwtAdminTokenService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.util.MultiValueMap;
import org.springframework.util.StringUtils;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;
import org.springframework.web.socket.server.HandshakeInterceptor;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.Map;

@Configuration
@EnableWebSocket
@EnableScheduling
@RequiredArgsConstructor
public class DashboardWebSocketConfig implements WebSocketConfigurer {

    private final DashboardWebSocketHandler dashboardWebSocketHandler;
    private final JwtAdminTokenService jwtAdminTokenService;

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(dashboardWebSocketHandler, "/api/v1/im-admin/dashboard/ws")
                .addInterceptors(new AdminTokenHandshakeInterceptor(jwtAdminTokenService))
                .setAllowedOriginPatterns("*");
    }

    private static class AdminTokenHandshakeInterceptor implements HandshakeInterceptor {

        private final JwtAdminTokenService jwtAdminTokenService;

        private AdminTokenHandshakeInterceptor(JwtAdminTokenService jwtAdminTokenService) {
            this.jwtAdminTokenService = jwtAdminTokenService;
        }

        @Override
        public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                       WebSocketHandler wsHandler, Map<String, Object> attributes) {
            MultiValueMap<String, String> query = UriComponentsBuilder.fromUri(request.getURI()).build().getQueryParams();
            String token = query.getFirst("token");
            if (!StringUtils.hasText(token)) {
                response.setStatusCode(HttpStatus.UNAUTHORIZED);
                return false;
            }
            try {
                jwtAdminTokenService.parse("Bearer " + token);
                return true;
            } catch (SecurityException e) {
                response.setStatusCode(HttpStatus.UNAUTHORIZED);
                return false;
            }
        }

        @Override
        public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                   WebSocketHandler wsHandler, Exception exception) {
            // no-op
        }
    }
}
