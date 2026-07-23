package com.xy.lucky.connect.netty;

import com.xy.lucky.connect.limiter.UpstreamRateLimiter;
import com.xy.lucky.connect.message.inbound.ClientUpstreamMessageProcessor;
import com.xy.lucky.connect.message.inbound.InboundDispatcherProperties;
import com.xy.lucky.connect.message.inbound.InboundMessageDispatcher;
import com.xy.lucky.connect.mq.MessageBrokerPublisher;
import com.xy.lucky.core.constants.IMConstant;
import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.core.model.IMessageWrap;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.util.AttributeKey;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CompletableFuture;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link ClientInboundMessageHandler} 上行确认门控测试。
 * Broker 确认 → 回执 ACK_RESP；未确认 → 回执 SEND_FAILED(触发客户端重发)。
 */
class ClientInboundMessageHandlerTest {

    private static final AttributeKey<String> USER_ID_ATTR = AttributeKey.valueOf(IMConstant.IM_USER);

    private EmbeddedChannel channelWith(MessageBrokerPublisher publisher) {
        ClientUpstreamMessageProcessor processor = new ClientUpstreamMessageProcessor(publisher);
        InboundDispatcherProperties properties = new InboundDispatcherProperties();
        properties.setEnabled(false);
        InboundMessageDispatcher dispatcher = new InboundMessageDispatcher(properties, processor);
        ClientInboundMessageHandler handler = new ClientInboundMessageHandler(
                processor, dispatcher, UpstreamRateLimiter.disabled());
        EmbeddedChannel ch = new EmbeddedChannel(handler);
        ch.attr(USER_ID_ATTR).set("u1");
        return ch;
    }

    /** stub 一个发布确认结果。 */
    private MessageBrokerPublisher publisherReturning(boolean confirmed) {
        MessageBrokerPublisher publisher = mock(MessageBrokerPublisher.class);
        when(publisher.publishConfirmed(anyString(), any(), anyString(), any()))
                .thenReturn(CompletableFuture.completedFuture(confirmed));
        return publisher;
    }

    private EmbeddedChannel channelWith(InboundMessageDispatcher dispatcher, ClientUpstreamMessageProcessor processor) {
        ClientInboundMessageHandler handler = new ClientInboundMessageHandler(
                processor, dispatcher, UpstreamRateLimiter.disabled());
        EmbeddedChannel ch = new EmbeddedChannel(handler);
        ch.attr(USER_ID_ATTR).set("u1");
        return ch;
    }

    private IMessageWrap<Object> upstream() {
        return upstream("req-1");
    }

    private IMessageWrap<Object> upstream(String requestId) {
        return IMessageWrap.builder()
                .code(IMessageType.SINGLE_MESSAGE.getCode())
                .requestId(requestId)
                .data("hello")
                .build();
    }

    @Test
    void brokerConfirmed_repliesAck() {
        EmbeddedChannel ch = channelWith(publisherReturning(true));
        ch.writeInbound(upstream());

        IMessageWrap<?> reply = ch.readOutbound();
        assertThat(reply).isNotNull();
        assertThat(reply.getCode()).isEqualTo(IMessageType.ACK_RESP.getCode());
        assertThat(reply.getRequestId()).isEqualTo("req-1");
    }

    @Test
    void brokerNotConfirmed_repliesSendFailed() {
        EmbeddedChannel ch = channelWith(publisherReturning(false));
        ch.writeInbound(upstream());

        IMessageWrap<?> reply = ch.readOutbound();
        assertThat(reply).isNotNull();
        assertThat(reply.getCode()).isEqualTo(IMessageType.SEND_FAILED.getCode());
        assertThat(reply.getRequestId()).isEqualTo("req-1");
    }

    @Test
    void overRateLimit_repliesSendFailed_withoutTouchingMq() {
        MessageBrokerPublisher publisher = publisherReturning(true);
        ClientUpstreamMessageProcessor processor = new ClientUpstreamMessageProcessor(publisher);
        // 直投模式：放行的帧会同步走到 MQ；被频控丢弃的帧不应触达 MQ
        InboundDispatcherProperties properties = new InboundDispatcherProperties();
        properties.setEnabled(false);
        InboundMessageDispatcher dispatcher = new InboundMessageDispatcher(properties, processor);
        // rate=1/s、burst=2：紧凑发送 5 帧 → 前 2 帧放行、后 3 帧超频
        UpstreamRateLimiter limiter = new UpstreamRateLimiter(1, 2);

        ClientInboundMessageHandler handler = new ClientInboundMessageHandler(processor, dispatcher, limiter);
        EmbeddedChannel ch = new EmbeddedChannel(handler);
        ch.attr(USER_ID_ATTR).set("u1");

        for (int i = 0; i < 5; i++) {
            ch.writeInbound(upstream("req-" + i));
        }

        int ackResp = 0;
        int sendFailed = 0;
        IMessageWrap<?> reply;
        while ((reply = ch.readOutbound()) != null) {
            if (reply.getCode().equals(IMessageType.ACK_RESP.getCode())) {
                ackResp++;
            } else if (reply.getCode().equals(IMessageType.SEND_FAILED.getCode())) {
                sendFailed++;
            }
        }
        assertThat(ackResp).as("突发额度内放行 2 帧").isEqualTo(2);
        assertThat(sendFailed).as("超频丢弃 3 帧并回执 SEND_FAILED").isEqualTo(3);
        // 被频控拒绝的帧绝不触达 MQ：仅放行的 2 帧发布
        verify(publisher, times(2)).publishConfirmed(anyString(), any(), anyString(), any());
        // 连接未被关闭（偶发突发不该断连）
        assertThat(ch.isActive()).isTrue();
    }

    @Test
    void dispatcherRejected_repliesSendFailedWithoutTouchingMq() {
        MessageBrokerPublisher publisher = mock(MessageBrokerPublisher.class);
        ClientUpstreamMessageProcessor processor = new ClientUpstreamMessageProcessor(publisher);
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

    @Test
    void clientCannotOverrideTrustedSenderMetadata() {
        MessageBrokerPublisher publisher = publisherReturning(true);
        EmbeddedChannel ch = channelWith(publisher);
        IMessageWrap<Object> message = upstream();
        message.setMetadata(new HashMap<>(Map.of(
                "fromId", "victim",
                "brokerId", "attacker"
        )));

        ch.writeInbound(message);

        assertThat(message.getMetadata()).containsEntry("fromId", "u1");
        assertThat(message.getMetadata()).doesNotContainEntry("brokerId", "attacker");
    }
}
