package com.xy.lucky.connect.netty;

import com.xy.lucky.connect.message.inbound.ClientUpstreamMessageProcessor;
import com.xy.lucky.connect.message.inbound.InboundDispatcherProperties;
import com.xy.lucky.connect.message.inbound.InboundMessageDispatcher;
import com.xy.lucky.connect.mq.RabbitMQService;
import com.xy.lucky.connect.netty.service.HeartbeatTimeoutWheel;
import com.xy.lucky.core.constants.IMConstant;
import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.core.model.IMessageWrap;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.util.AttributeKey;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * {@link ClientInboundMessageHandler} 上行确认门控测试。
 * Broker 确认 → 回执 ACK_RESP；未确认 → 回执 SEND_FAILED(触发客户端重发)。
 */
class ClientInboundMessageHandlerTest {

    private static final AttributeKey<String> USER_ID_ATTR = AttributeKey.valueOf(IMConstant.IM_USER);

    private EmbeddedChannel channelWith(RabbitMQService rabbitMQService) {
        HeartbeatTimeoutWheel wheel = mock(HeartbeatTimeoutWheel.class);
        ClientInboundMessageHandler handler = new ClientInboundMessageHandler(rabbitMQService, wheel);
        EmbeddedChannel ch = new EmbeddedChannel(handler);
        ch.attr(USER_ID_ATTR).set("u1");
        return ch;
    }

    /** stub 一个发布确认结果。 */
    private RabbitMQService rabbitReturning(boolean confirmed) {
        RabbitMQService rabbit = mock(RabbitMQService.class);
        when(rabbit.sendToBrokerConfirmed(anyString(), anyString(), any()))
                .thenReturn(CompletableFuture.completedFuture(confirmed));
        return rabbit;
    }

    private EmbeddedChannel channelWith(InboundMessageDispatcher dispatcher, ClientUpstreamMessageProcessor processor) {
        HeartbeatTimeoutWheel wheel = mock(HeartbeatTimeoutWheel.class);
        ClientInboundMessageHandler handler = new ClientInboundMessageHandler(wheel, processor, dispatcher);
        EmbeddedChannel ch = new EmbeddedChannel(handler);
        ch.attr(USER_ID_ATTR).set("u1");
        return ch;
    }

    private IMessageWrap<Object> upstream() {
        return IMessageWrap.builder()
                .code(IMessageType.SINGLE_MESSAGE.getCode())
                .requestId("req-1")
                .data("hello")
                .build();
    }

    @Test
    void brokerConfirmed_repliesAck() {
        EmbeddedChannel ch = channelWith(rabbitReturning(true));
        ch.writeInbound(upstream());

        IMessageWrap<?> reply = ch.readOutbound();
        assertThat(reply).isNotNull();
        assertThat(reply.getCode()).isEqualTo(IMessageType.ACK_RESP.getCode());
        assertThat(reply.getRequestId()).isEqualTo("req-1");
    }

    @Test
    void brokerNotConfirmed_repliesSendFailed() {
        EmbeddedChannel ch = channelWith(rabbitReturning(false));
        ch.writeInbound(upstream());

        IMessageWrap<?> reply = ch.readOutbound();
        assertThat(reply).isNotNull();
        assertThat(reply.getCode()).isEqualTo(IMessageType.SEND_FAILED.getCode());
        assertThat(reply.getRequestId()).isEqualTo("req-1");
    }

    @Test
    void dispatcherRejected_repliesSendFailedWithoutTouchingMq() {
        RabbitMQService rabbit = mock(RabbitMQService.class);
        ClientUpstreamMessageProcessor processor = new ClientUpstreamMessageProcessor(rabbit);
        InboundDispatcherProperties properties = new InboundDispatcherProperties();
        properties.setEnabled(true);
        InboundMessageDispatcher dispatcher = new InboundMessageDispatcher(properties, processor);

        EmbeddedChannel ch = channelWith(dispatcher, processor);
        ch.writeInbound(upstream());

        IMessageWrap<?> reply = ch.readOutbound();
        assertThat(reply).isNotNull();
        assertThat(reply.getCode()).isEqualTo(IMessageType.SEND_FAILED.getCode());
        assertThat(reply.getRequestId()).isEqualTo("req-1");
    }
}
