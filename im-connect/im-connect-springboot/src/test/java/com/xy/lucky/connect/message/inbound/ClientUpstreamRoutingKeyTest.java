package com.xy.lucky.connect.message.inbound;

import com.xy.lucky.connect.mq.MessageBrokerPublisher;
import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.core.model.IMessageWrap;
import io.netty.channel.ChannelHandlerContext;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 上行分区路由键的跨服务契约测试。
 * <p>im-message 的 {@code RabbitTopologyConfig} 只声明了 {@code IM-MESSAGE.0..N-1} 这 N 条绑定；
 * connect 一旦算出范围外的键，DirectExchange 会直接丢弃消息。这里把「键必然落在绑定集合内」
 * 和「同一会话双向同分区」两条不变量固定下来。</p>
 */
class ClientUpstreamRoutingKeyTest {

    /** 与 im-message 侧 lucky.im.message.upstream.partition-count 及 MessageRabbitConstants.UPSTREAM_ROUTING_KEY 对齐。 */
    private static final int PARTITION_COUNT = 64;
    private static final String ROUTING_KEY_BASE = "IM-MESSAGE";
    /** 与 im-live 侧 lucky.im.live.rabbitmq.upstream.routing-key 对齐。 */
    private static final String LIVE_ROUTING_KEY = "IM-LIVE";

    /** 用一个全新的 processor 投递一条消息，返回它实际使用的路由键（publishConfirmed 的 destination）。 */
    private String routingKeyOf(boolean partitionEnabled, String fromId, String toId) {
        return routingKeyOf(partitionEnabled, fromId, toId, IMessageType.SINGLE_MESSAGE, single(fromId, toId));
    }

    private String routingKeyOf(boolean partitionEnabled, String fromId, String toId,
                                IMessageType type, IMessageWrap<Object> message) {
        MessageBrokerPublisher publisher = mock(MessageBrokerPublisher.class);
        when(publisher.transport()).thenReturn("rabbitmq");
        when(publisher.publishConfirmed(anyString(), any(), anyString(), any()))
                .thenReturn(CompletableFuture.completedFuture(true));

        ClientUpstreamMessageProcessor processor = new ClientUpstreamMessageProcessor(publisher);
        ReflectionTestUtils.setField(processor, "routingKeyPrefix", "IM-");
        ReflectionTestUtils.setField(processor, "clientUpstreamRoutingKey", "");
        ReflectionTestUtils.setField(processor, "liveUpstreamRoutingKey", LIVE_ROUTING_KEY);
        ReflectionTestUtils.setField(processor, "upstreamPartitionEnabled", partitionEnabled);
        ReflectionTestUtils.setField(processor, "upstreamPartitionCount", PARTITION_COUNT);

        processor.process(mock(ChannelHandlerContext.class), message, fromId, type);

        ArgumentCaptor<String> destination = ArgumentCaptor.forClass(String.class);
        verify(publisher).publishConfirmed(destination.capture(), any(), anyString(), any());
        return destination.getValue();
    }

    @Test
    void everyRoutingKeyFallsInsideDeclaredBindings() {
        for (int i = 0; i < 300; i++) {
            String routingKey = routingKeyOf(true, "u" + i, "peer" + (i * 7));

            assertThat(routingKey).startsWith(ROUTING_KEY_BASE + ".");
            int partition = Integer.parseInt(routingKey.substring(ROUTING_KEY_BASE.length() + 1));
            assertThat(partition)
                    .as("routingKey=%s 必须落在 im-message 声明的 0..%d 绑定内", routingKey, PARTITION_COUNT - 1)
                    .isBetween(0, PARTITION_COUNT - 1);
        }
    }

    @Test
    void bothDirectionsOfSameConversationShareOnePartition() {
        assertThat(routingKeyOf(true, "bob", "alice"))
                .isEqualTo(routingKeyOf(true, "alice", "bob"));
    }

    @Test
    void partitionDisabledKeepsLegacySingleQueueRoutingKey() {
        assertThat(routingKeyOf(false, "alice", "bob")).isEqualTo(ROUTING_KEY_BASE);
    }

    /** 呼叫信令直投 im-live：无论分区开关，恒走 IM-LIVE 路由键，与消息类分流。 */
    @Test
    void videoMessageRoutesToLiveRegardlessOfPartitioning() {
        assertThat(routingKeyOf(true, "alice", "bob", IMessageType.VIDEO_MESSAGE, video("alice", "bob")))
                .isEqualTo(LIVE_ROUTING_KEY);
        assertThat(routingKeyOf(false, "alice", "bob", IMessageType.VIDEO_MESSAGE, video("alice", "bob")))
                .isEqualTo(LIVE_ROUTING_KEY);
    }

    private IMessageWrap<Object> video(String fromId, String toId) {
        Map<String, Object> data = new HashMap<>();
        data.put("fromId", fromId);
        data.put("toId", toId);
        data.put("type", 700);
        return IMessageWrap.builder()
                .code(IMessageType.VIDEO_MESSAGE.getCode())
                .requestId("call-" + fromId + "-" + toId)
                .data(data)
                .build();
    }

    private IMessageWrap<Object> single(String fromId, String toId) {
        Map<String, Object> data = new HashMap<>();
        data.put("fromId", fromId);
        data.put("toId", toId);
        data.put("content", "hi");
        return IMessageWrap.builder()
                .code(IMessageType.SINGLE_MESSAGE.getCode())
                .requestId("req-" + fromId + "-" + toId)
                .data(data)
                .build();
    }
}
