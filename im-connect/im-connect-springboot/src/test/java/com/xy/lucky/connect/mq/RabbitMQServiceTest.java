package com.xy.lucky.connect.mq;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.ReturnedMessage;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import com.xy.lucky.connect.message.MessageHandler;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;

/**
 * {@link RabbitMQService#publishConfirmed} 发布确认门控测试。
 * 只有 Broker ack 才返回 true；nack、发送同步异常、参数为空均返回 false，
 * 保证上行入口据此决定是否回执客户端“已接收”，不丢消息。
 */
class RabbitMQServiceTest {

    private RabbitTemplate rabbitTemplate;
    private RabbitMQService service;

    @BeforeEach
    void setUp() {
        rabbitTemplate = mock(RabbitTemplate.class);
        MessageHandler messageHandler = mock(MessageHandler.class);
        service = new RabbitMQService(rabbitTemplate, messageHandler);
        ReflectionTestUtils.setField(service, "exchangeName", "IM-SERVER");
        ReflectionTestUtils.setField(service, "confirmTimeoutMs", 2000L);
    }

    /** 让 convertAndSend 在被调用时按给定 ack 完成关联的 CorrelationData future。 */
    private void stubConfirm(boolean ack, String reason) {
        doAnswer(invocation -> {
            CorrelationData cd = invocation.getArgument(3, CorrelationData.class);
            cd.getFuture().complete(new CorrelationData.Confirm(ack, reason));
            return null;
        }).when(rabbitTemplate).convertAndSend(anyString(), anyString(), anyString(), any(CorrelationData.class));
    }

    @Test
    void brokerAck_completesTrue() throws Exception {
        stubConfirm(true, null);
        CompletableFuture<Boolean> result = service.publishConfirmed("IM-MESSAGE", null, "payload", "corr-1");
        assertThat(result.get(1, TimeUnit.SECONDS)).isTrue();
    }

    @Test
    void brokerNack_completesFalse() throws Exception {
        stubConfirm(false, "queue full");
        CompletableFuture<Boolean> result = service.publishConfirmed("IM-MESSAGE", null, "payload", "corr-2");
        assertThat(result.get(1, TimeUnit.SECONDS)).isFalse();
    }

    /**
     * 无匹配队列（如上行分区数两侧不一致）时 Broker 先 return 再 ack。
     * 若只看 ack 会回执客户端“已接收”，而消息已被丢弃——必须判定为失败。
     */
    @Test
    void unroutableMessage_completesFalseDespiteAck() throws Exception {
        doAnswer(invocation -> {
            CorrelationData cd = invocation.getArgument(3, CorrelationData.class);
            cd.setReturned(new ReturnedMessage(
                    new Message("payload".getBytes(StandardCharsets.UTF_8)),
                    312, "NO_ROUTE", "IM-SERVER", "IM-MESSAGE.99"));
            cd.getFuture().complete(new CorrelationData.Confirm(true, null));
            return null;
        }).when(rabbitTemplate).convertAndSend(anyString(), anyString(), anyString(), any(CorrelationData.class));

        CompletableFuture<Boolean> result = service.publishConfirmed("IM-MESSAGE.99", null, "payload", "corr-unroutable");

        assertThat(result.get(1, TimeUnit.SECONDS)).isFalse();
    }

    @Test
    void syncSendException_completesFalseImmediately() throws Exception {
        doThrow(new AmqpException("broker down"))
                .when(rabbitTemplate).convertAndSend(anyString(), anyString(), anyString(), any(CorrelationData.class));

        CompletableFuture<Boolean> result = service.publishConfirmed("IM-MESSAGE", null, "payload", "corr-3");

        assertThat(result.isDone()).isTrue();
        assertThat(result.get(1, TimeUnit.SECONDS)).isFalse();
    }

    @Test
    void blankArgs_completesFalse() throws Exception {
        assertThat(service.publishConfirmed("", null, "payload", "corr-4").get()).isFalse();
        assertThat(service.publishConfirmed("IM-MESSAGE", null, "  ", "corr-5").get()).isFalse();
    }
}
