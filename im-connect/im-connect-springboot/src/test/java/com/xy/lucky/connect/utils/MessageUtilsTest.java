package com.xy.lucky.connect.utils;

import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.core.model.IMessageWrap;
import io.netty.buffer.Unpooled;
import io.netty.channel.WriteBufferWaterMark;
import io.netty.channel.embedded.EmbeddedChannel;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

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
}
