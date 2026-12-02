package com.xy.lucky.connect.message.inbound;

import com.xy.lucky.connect.mq.MessageBrokerPublisher;
import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.core.model.IMessageWrap;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.WriteBufferWaterMark;
import io.netty.channel.embedded.EmbeddedChannel;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 上行回执（ACK / SEND_FAILED）的背压门控：通道可写才写出；出站缓冲已到高水位时丢弃回执并计数，
 * 不再往缓冲里堆（与下行扇出 pushIfWritable 同口径）。
 */
class ClientUpstreamReplyBackpressureTest {

    private ClientUpstreamMessageProcessor processor(boolean confirmed) {
        MessageBrokerPublisher publisher = mock(MessageBrokerPublisher.class);
        when(publisher.transport()).thenReturn("rabbitmq");
        when(publisher.publishConfirmed(anyString(), any(), anyString(), any()))
                .thenReturn(CompletableFuture.completedFuture(confirmed));
        ClientUpstreamMessageProcessor processor = new ClientUpstreamMessageProcessor(publisher);
        ReflectionTestUtils.setField(processor, "routingKeyPrefix", "IM-");
        ReflectionTestUtils.setField(processor, "clientUpstreamRoutingKey", "");
        ReflectionTestUtils.setField(processor, "liveUpstreamRoutingKey", "IM-LIVE");
        ReflectionTestUtils.setField(processor, "upstreamPartitionEnabled", true);
        ReflectionTestUtils.setField(processor, "upstreamPartitionCount", 64);
        return processor;
    }

    private static IMessageWrap<Object> single() {
        Map<String, Object> data = new HashMap<>();
        data.put("fromId", "u1");
        data.put("toId", "u2");
        return IMessageWrap.builder().code(IMessageType.SINGLE_MESSAGE.getCode()).requestId("r1").data(data).build();
    }

    private static ChannelHandlerContext ctxOf(EmbeddedChannel ch) {
        ChannelHandlerContext ctx = mock(ChannelHandlerContext.class);
        when(ctx.channel()).thenReturn(ch);
        return ctx;
    }

    @Test
    void ackIsWrittenWhenChannelWritable() {
        EmbeddedChannel ch = new EmbeddedChannel();
        ClientUpstreamMessageProcessor processor = processor(true);

        processor.process(ctxOf(ch), single(), "u1", IMessageType.SINGLE_MESSAGE);

        Object out = ch.readOutbound();
        assertThat(out).isInstanceOf(IMessageWrap.class);
        assertThat(((IMessageWrap<?>) out).getCode()).isEqualTo(IMessageType.ACK_RESP.getCode());
        assertThat(processor.getDroppedReplies()).isZero();
        ch.finishAndReleaseAll();
    }

    @Test
    void ackIsDroppedAndCountedWhenChannelNotWritable() {
        EmbeddedChannel ch = new EmbeddedChannel();
        ch.config().setWriteBufferWaterMark(new WriteBufferWaterMark(1, 2));
        ch.write(Unpooled.wrappedBuffer(new byte[64])); // 未 flush，超高水位 → 不可写
        assertThat(ch.isWritable()).isFalse();
        ClientUpstreamMessageProcessor processor = processor(true);

        processor.process(ctxOf(ch), single(), "u1", IMessageType.SINGLE_MESSAGE);

        assertThat(processor.getDroppedReplies()).isEqualTo(1);
        ch.flush();
        Object first = ch.readOutbound();
        assertThat(first).as("出站只有那份 64 字节，ACK 没被堆进缓冲").isInstanceOf(ByteBuf.class);
        ((ByteBuf) first).release();
        assertThat((Object) ch.readOutbound()).isNull();
        ch.finishAndReleaseAll();
    }

    @Test
    void sendFailedIsAlsoGated() {
        EmbeddedChannel ch = new EmbeddedChannel();
        ch.config().setWriteBufferWaterMark(new WriteBufferWaterMark(1, 2));
        ch.write(Unpooled.wrappedBuffer(new byte[64]));
        ClientUpstreamMessageProcessor processor = processor(false); // 未确认 → SEND_FAILED

        processor.process(ctxOf(ch), single(), "u1", IMessageType.SINGLE_MESSAGE);

        assertThat(processor.getDroppedReplies()).isEqualTo(1);
        ch.finishAndReleaseAll();
    }

    @Test
    void inactiveChannel_isNotCountedAsDropped() {
        EmbeddedChannel ch = new EmbeddedChannel();
        ch.close();
        ClientUpstreamMessageProcessor processor = processor(true);

        processor.process(ctxOf(ch), single(), "u1", IMessageType.SINGLE_MESSAGE);

        assertThat(processor.getDroppedReplies()).as("失活通道是正常离线，不计入背压丢弃").isZero();
    }
}
