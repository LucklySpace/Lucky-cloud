package com.xy.lucky.message.controller;

import com.xy.lucky.core.model.IMessage;
import com.xy.lucky.core.model.IMSingleMessage;
import com.xy.lucky.message.api.vo.SingleMessageSendVo;
import com.xy.lucky.message.service.MessageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * HTTP 接口功能测试：im-message 消息入口 {@link MessageController}（WebFlux / WebTestClient 范式）。
 *
 * <p>身份取网关注入的 {@code X-User-Id} 头；服务层 mock，聚焦路由、请求体绑定（自定义
 * wrapped-payload 反序列化）、{@code @Valid} 校验与响应序列化契约。校验失败走 WebFlux 默认 400。
 */
class MessageControllerHttpTest {

    private MessageService messageService;
    private WebTestClient client;

    @BeforeEach
    void setUp() {
        messageService = mock(MessageService.class);
        // 直接执行的 Executor：subscribeOn 在测试里同步跑，保持断言确定性（生产用虚拟线程池）。
        client = WebTestClient.bindToController(new MessageController(messageService, Runnable::run)).build();
    }

    @Test
    void sendSingleShouldReturnMessageVo() {
        IMSingleMessage out = new IMSingleMessage();
        out.setFromId("1");
        out.setToId("2");
        out.setMessageTempId("tmp-1");
        out.setMessageContentType(1);
        out.setMessageTime(1710000000000L);
        out.setMessageBody(new IMessage.TextMessageBody().setText("hello"));
        when(messageService.sendSingleMessage(any())).thenReturn(new SingleMessageSendVo(out));

        client.post().uri("/api/v1/message/single")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {"message":{"fromId":"1","toId":"2","messageTempId":"tmp-1","messageContentType":1,"messageTime":1710000000000,"messageBody":{"text":"hello"}}}
                        """)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.message.fromId").isEqualTo("1")
                .jsonPath("$.message.toId").isEqualTo("2");
    }

    @Test
    void acknowledgeShouldReturnResultSuccess() {
        client.post().uri("/api/v1/message/ack")
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-User-Id", "10001")
                .bodyValue("{\"messageId\":9001}")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.code").isEqualTo(200);
    }

    @Test
    void acknowledgeShouldRejectMissingMessageId() {
        client.post().uri("/api/v1/message/ack")
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-User-Id", "10001")
                .bodyValue("{}")
                .exchange()
                .expectStatus().isBadRequest();
    }

    /**
     * 阻塞的服务调用必须被 {@code subscribeOn} 移出订阅线程（生产即事件循环线程），
     * 否则一次慢 Redis/Dubbo 会拖住该事件循环上的所有连接。这里用一个"记录执行线程"的
     * Executor 断言服务方法确实跑在该 Executor 的线程上，而非直接内联在订阅线程。
     */
    @Test
    void blockingServiceCallIsOffloadedToProvidedExecutor() {
        java.util.concurrent.atomic.AtomicReference<Thread> serviceThread = new java.util.concurrent.atomic.AtomicReference<>();
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newSingleThreadExecutor(r -> new Thread(r, "offload-probe"));
        try {
            MessageService svc = mock(MessageService.class);
            IMSingleMessage out = new IMSingleMessage();
            out.setFromId("1");
            out.setToId("2");
            out.setMessageTempId("tmp-1");
            out.setMessageContentType(1);
            out.setMessageTime(1710000000000L);
            out.setMessageBody(new IMessage.TextMessageBody().setText("hi"));
            when(svc.sendSingleMessage(any())).thenAnswer(inv -> {
                serviceThread.set(Thread.currentThread());
                return new SingleMessageSendVo(out);
            });
            WebTestClient offloaded = WebTestClient.bindToController(new MessageController(svc, pool)).build();
            offloaded.post().uri("/api/v1/message/single")
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue("""
                            {"message":{"fromId":"1","toId":"2","messageTempId":"tmp-1","messageContentType":1,"messageTime":1710000000000,"messageBody":{"text":"hi"}}}
                            """)
                    .exchange()
                    .expectStatus().isOk();
            org.assertj.core.api.Assertions.assertThat(serviceThread.get()).isNotNull();
            org.assertj.core.api.Assertions.assertThat(serviceThread.get().getName()).isEqualTo("offload-probe");
        } finally {
            pool.shutdownNow();
        }
    }
}
