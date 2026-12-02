package com.xy.lucky.connect.utils;

import com.xy.lucky.connect.channel.UserChannelMap;
import com.xy.lucky.connect.message.EncodedDownlink;
import com.xy.lucky.core.enums.IMDeviceType;
import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.core.model.IMessageWrap;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.WriteBufferWaterMark;
import io.netty.channel.embedded.EmbeddedChannel;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link MessageUtils#pushIfWritable} 背压推送测试：
 * 仅当 channel 活跃且可写时才写出；null/失活/超高水位(不可写) 一律跳过。
 */
class MessageUtilsTest {

    private IMessageWrap<Object> wrap() {
        return IMessageWrap.builder().code(IMessageType.SINGLE_MESSAGE.getCode()).requestId("r").build();
    }

    @Test
    void writesWhenWritable() {
        EmbeddedChannel ch = new EmbeddedChannel();
        IMessageWrap<Object> msg = wrap();

        boolean pushed = MessageUtils.pushIfWritable(ch, msg);

        assertThat(pushed).isTrue();
        assertThat((Object) ch.readOutbound()).isSameAs(msg);
        ch.finishAndReleaseAll();
    }

    @Test
    void skipsWhenNotWritable() {
        EmbeddedChannel ch = new EmbeddedChannel();
        // 设置极低高水位，并写入未 flush 的数据使出站缓冲超过高水位 → isWritable=false
        ch.config().setWriteBufferWaterMark(new WriteBufferWaterMark(1, 2));
        ch.write(Unpooled.wrappedBuffer(new byte[64]));
        assertThat(ch.isWritable()).isFalse();

        boolean pushed = MessageUtils.pushIfWritable(ch, wrap());

        assertThat(pushed).isFalse();
        ch.finishAndReleaseAll();
    }

    @Test
    void skipsWhenNullOrInactive() {
        assertThat(MessageUtils.pushIfWritable(null, wrap())).isFalse();

        EmbeddedChannel closed = new EmbeddedChannel();
        closed.close();
        assertThat(MessageUtils.pushIfWritable(closed, wrap())).isFalse();
    }

    // ==================== 控制面回包 send 的背压门控 ====================

    private static ChannelHandlerContext ctxOf(EmbeddedChannel ch) {
        ChannelHandlerContext ctx = mock(ChannelHandlerContext.class);
        when(ctx.channel()).thenReturn(ch);
        return ctx;
    }

    @Test
    void sendWritesWhenWritable() {
        EmbeddedChannel ch = new EmbeddedChannel();
        IMessageWrap<Object> msg = wrap();

        assertThat(MessageUtils.send(ctxOf(ch), msg)).isTrue();
        assertThat((Object) ch.readOutbound()).isSameAs(msg);
        ch.finishAndReleaseAll();
    }

    @Test
    void sendDropsWhenNotWritable() {
        EmbeddedChannel ch = new EmbeddedChannel();
        ch.config().setWriteBufferWaterMark(new WriteBufferWaterMark(1, 2));
        ch.write(Unpooled.wrappedBuffer(new byte[64])); // 未 flush，出站缓冲超高水位 → isWritable=false
        assertThat(ch.isWritable()).isFalse();
        long before = MessageUtils.getDroppedUnwritable();

        assertThat(MessageUtils.send(ctxOf(ch), wrap())).isFalse();

        assertThat(MessageUtils.getDroppedUnwritable()).isEqualTo(before + 1);
        ch.flush();
        Object first = ch.readOutbound();
        assertThat(first).as("出站只有那份 64 字节，回包没被堆进缓冲").isInstanceOf(io.netty.buffer.ByteBuf.class);
        ((io.netty.buffer.ByteBuf) first).release();
        assertThat((Object) ch.readOutbound()).isNull();
        ch.finishAndReleaseAll();
    }

    // ==================== 扇出共享编码载体 ====================

    @Test
    void fanOutSharesSingleEncodedDownlinkAcrossChannels() {
        EmbeddedChannel ch1 = new EmbeddedChannel();
        EmbeddedChannel ch2 = new EmbeddedChannel();
        IMessageWrap<Object> msg = wrap();
        msg.setIds(List.of("u1", "u2"));

        MessageUtils.fanOut(msg, "SINGLE_MESSAGE",
                userId -> "u1".equals(userId) ? List.of(ch1) : List.of(ch2),
                LoggerFactory.getLogger("test"));

        Object out1 = ch1.readOutbound();
        Object out2 = ch2.readOutbound();
        // 两个通道拿到同一个共享载体：编码只会发生一次
        assertThat(out1).isInstanceOf(EncodedDownlink.class).isSameAs(out2);
        assertThat(((EncodedDownlink) out1).wrap()).isSameAs(msg);
        ch1.finishAndReleaseAll();
        ch2.finishAndReleaseAll();
    }

    // ==================== per-device 同步批「按槽推」的通道定向 ====================

    @Test
    void resolvesAllChannelsWhenNoTargetGroup() {
        UserChannelMap userChannelMap = mock(UserChannelMap.class);

        MessageUtils.resolveTargetChannels(userChannelMap, new IMessageWrap<>(), "u1");

        verify(userChannelMap).getChannelsByUser("u1");
    }

    @Test
    void resolvesOnlySlotChannelWhenTargetGroupPresent() {
        UserChannelMap userChannelMap = mock(UserChannelMap.class);

        MessageUtils.resolveTargetChannels(userChannelMap,
                new IMessageWrap<>().setTargetDeviceGroup("MOBILE"), "u1");

        verify(userChannelMap).getChannelsByUserAndGroup("u1", IMDeviceType.DeviceGroup.MOBILE);
    }

    @Test
    void fallsBackToAllChannelsWhenTargetGroupInvalid() {
        UserChannelMap userChannelMap = mock(UserChannelMap.class);

        MessageUtils.resolveTargetChannels(userChannelMap,
                new IMessageWrap<>().setTargetDeviceGroup("NOPE"), "u1");

        verify(userChannelMap).getChannelsByUser("u1");
    }
}
