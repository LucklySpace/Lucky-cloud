package com.xy.lucky.gateway.config;

import com.alibaba.csp.sentinel.adapter.gateway.sc.callback.BlockRequestHandler;
import com.alibaba.csp.sentinel.adapter.gateway.sc.callback.GatewayCallbackManager;
import com.alibaba.csp.sentinel.slots.block.degrade.DegradeException;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.server.ServerResponse;

import java.util.HashMap;
import java.util.Map;

/**
 * Sentinel 网关限流/熔断兜底响应。
 * <p>
 * 默认情况下 Sentinel 被限流时返回原始文本（"Blocked by Sentinel: FlowException"），
 * 对企业级客户端不友好且无结构。此处注册统一的 {@link BlockRequestHandler}：
 * <ul>
 *   <li>熔断降级(DegradeException) → 503，提示服务暂不可用；</li>
 *   <li>限流/系统保护/热点/授权 → 429，提示稍后重试。</li>
 * </ul>
 * 返回结构与 {@code ResponseUtil.writeJson} 保持一致（code/message/timestamp），
 * 便于客户端统一处理退避重试。
 */
@Slf4j
@Configuration
public class SentinelBlockHandlerConfig {

    @PostConstruct
    public void initBlockHandler() {
        BlockRequestHandler handler = (exchange, ex) -> {
            boolean degraded = ex instanceof DegradeException;
            HttpStatus status = degraded ? HttpStatus.SERVICE_UNAVAILABLE : HttpStatus.TOO_MANY_REQUESTS;
            String message = degraded ? "服务暂时不可用，请稍后重试" : "请求过于频繁，请稍后重试";

            Map<String, Object> body = new HashMap<>(4);
            body.put("code", status.value());
            body.put("message", message);
            body.put("timestamp", System.currentTimeMillis());

            return ServerResponse.status(status)
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(body);
        };
        GatewayCallbackManager.setBlockHandler(handler);
        log.info("Sentinel 网关限流/熔断兜底响应处理器已注册");
    }
}
