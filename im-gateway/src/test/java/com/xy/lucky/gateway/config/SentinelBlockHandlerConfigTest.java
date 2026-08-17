package com.xy.lucky.gateway.config;

import com.alibaba.csp.sentinel.adapter.gateway.sc.callback.BlockRequestHandler;
import com.alibaba.csp.sentinel.adapter.gateway.sc.callback.GatewayCallbackManager;
import com.alibaba.csp.sentinel.slots.block.degrade.DegradeException;
import com.alibaba.csp.sentinel.slots.block.flow.FlowException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.reactive.function.server.EntityResponse;
import org.springframework.web.reactive.function.server.ServerResponse;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Sentinel 网关限流/熔断兜底响应契约（GW-020/021）：限流 429、熔断 503，体结构 code/message/timestamp。
 * 锁定兜底状态码与文案，防客户端退避重试逻辑被误改破坏。
 */
class SentinelBlockHandlerConfigTest {

    private BlockRequestHandler registeredHandler() {
        new SentinelBlockHandlerConfig().initBlockHandler();
        return GatewayCallbackManager.getBlockHandler();
    }

    @Test
    void flowBlockedReturns429() {
        ServerResponse response = registeredHandler()
                .handleRequest(exchange(), new FlowException("gw-flow")).block();

        assertThat(response.statusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        Map<?, ?> body = (Map<?, ?>) ((EntityResponse<?>) response).entity();
        assertThat(body.get("code")).isEqualTo(429);
        assertThat(body.get("message")).isEqualTo("请求过于频繁，请稍后重试");
    }

    @Test
    void degradeReturns503() {
        ServerResponse response = registeredHandler()
                .handleRequest(exchange(), new DegradeException("degrade")).block();

        assertThat(response.statusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        Map<?, ?> body = (Map<?, ?>) ((EntityResponse<?>) response).entity();
        assertThat(body.get("code")).isEqualTo(503);
        assertThat(body.get("message")).isEqualTo("服务暂时不可用，请稍后重试");
    }

    private MockServerWebExchange exchange() {
        return MockServerWebExchange.from(MockServerHttpRequest.get("/api/test").build());
    }
}
