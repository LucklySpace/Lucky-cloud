package com.xy.lucky.business.controller;

import com.xy.lucky.business.api.vo.chat.ChatSessionVo;
import com.xy.lucky.business.service.ChatService;
import com.xy.lucky.business.web.CurrentUserId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.reactive.BindingContext;
import org.springframework.web.reactive.result.method.HandlerMethodArgumentResolver;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.concurrent.Executor;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * HTTP 接口功能测试：im-business 会话接口 {@link ChatController}（WebFlux）。
 * 重点验证 {@code @CurrentUserId} 注入（ownerId 恒取可信身份，杜绝越权看/改他人会话）。
 */
class ChatControllerTest {

    private ChatService chatService;
    private WebTestClient client;

    @BeforeEach
    void setUp() {
        chatService = mock(ChatService.class);
        Executor direct = Runnable::run;
        ChatController controller = new ChatController(chatService, direct);
        client = WebTestClient.bindToController(controller)
                .argumentResolvers(cfg -> cfg.addCustomResolver(new HandlerMethodArgumentResolver() {
                    @Override
                    public boolean supportsParameter(MethodParameter parameter) {
                        return parameter.hasParameterAnnotation(CurrentUserId.class);
                    }

                    @Override
                    public Mono<Object> resolveArgument(MethodParameter parameter, BindingContext bindingContext,
                                                        ServerWebExchange exchange) {
                        return Mono.just(1001L);
                    }
                }))
                .build();
    }

    @Test
    void oneShouldUseResolvedUserIdIgnoringClientOwnerId() {
        when(chatService.one(eq(1001L), eq(1L))).thenReturn(mock(ChatSessionVo.class));

        client.get().uri("/api/v1/chat/one?ownerId=9999&sessionId=1")
                .exchange()
                .expectStatus().isOk();

        // ownerId 恒取可信身份，忽略客户端自报 9999
        verify(chatService).one(eq(1001L), eq(1L));
    }
}
