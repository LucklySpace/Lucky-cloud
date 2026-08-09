package com.xy.lucky.connect.message;

import com.xy.lucky.connect.netty.service.tcp.codec.json.TcpJsonMessageHandler;
import com.xy.lucky.connect.netty.service.tcp.codec.proto.TcpProtobufMessageHandler;
import com.xy.lucky.connect.netty.service.websocket.codec.json.JsonMessageHandler;
import com.xy.lucky.connect.netty.service.websocket.codec.proto.ProtobufMessageHandler;
import com.xy.lucky.connect.utils.JacksonUtil;
import com.xy.lucky.connect.utils.ProtoMessageMapper;
import com.xy.lucky.core.model.IMessageWrap;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.handler.codec.http.websocketx.BinaryWebSocketFrame;
import io.netty.handler.codec.http.websocketx.TextWebSocketFrame;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 下行「编码一次·零拷贝扇出」链路测试：
 * - EncodedDownlink 的编码结果与旧“逐通道各编一次”路径逐字节一致（线格式零变化）；
 * - 编码结果被缓存（多通道共享同一 byte[]，不重复编码）；
 * - 四个编解码器（WS/TCP × proto/json）都能识别共享载体并正确装帧；
 * - 解码去拷贝路径（nioBuffer / ByteBufInputStream）与原语义一致。
 */
class EncodedDownlinkTest {

    private IMessageWrap<Object> wrap() {
        IMessageWrap<Object> w = IMessageWrap.builder()
                .code(1002)
                .requestId("req-1")
                .timestamp(123L)
                .message("ok")
                .data(Map.of("type", 701, "toId", "10001"))
                .build();
        w.setIds(List.of("u1", "u2"));
        return w;
    }

    // ==================== 缓存语义 ====================

    @Test
    void protoBytesMatchLegacyEncodingAndAreCached() {
        IMessageWrap<Object> w = wrap();
        EncodedDownlink shared = new EncodedDownlink(w);

        byte[] legacy = ProtoMessageMapper.toProto(w).toByteArray();
        assertThat(shared.protoBytes()).isEqualTo(legacy);
        // 第二次取回的是同一数组实例：证明只编码一次
        assertThat(shared.protoBytes()).isSameAs(shared.protoBytes());
    }

    @Test
    void jsonBytesMatchLegacyEncodingAndAreCached() {
        IMessageWrap<Object> w = wrap();
        EncodedDownlink shared = new EncodedDownlink(w);

        byte[] legacy = JacksonUtil.toPlainJSONString(w).getBytes(StandardCharsets.UTF_8);
        assertThat(shared.jsonBytes()).isEqualTo(legacy);
        assertThat(shared.jsonBytes()).isSameAs(shared.jsonBytes());
    }

    // ==================== WS proto ====================

    @Test
    void wsProtoCodecWritesSharedBytesIdenticalToLegacyPath() {
        IMessageWrap<Object> w = wrap();

        EmbeddedChannel legacyCh = new EmbeddedChannel(new ProtobufMessageHandler());
        legacyCh.writeOutbound(w);
        BinaryWebSocketFrame legacyFrame = legacyCh.readOutbound();

        EncodedDownlink shared = new EncodedDownlink(w);
        EmbeddedChannel ch1 = new EmbeddedChannel(new ProtobufMessageHandler());
        EmbeddedChannel ch2 = new EmbeddedChannel(new ProtobufMessageHandler());
        ch1.writeOutbound(shared);
        ch2.writeOutbound(shared);
        BinaryWebSocketFrame f1 = ch1.readOutbound();
        BinaryWebSocketFrame f2 = ch2.readOutbound();

        assertThat(ByteBufUtil.equals(f1.content(), legacyFrame.content())).isTrue();
        assertThat(ByteBufUtil.equals(f2.content(), legacyFrame.content())).isTrue();

        legacyFrame.release();
        f1.release();
        f2.release();
        legacyCh.finishAndReleaseAll();
        ch1.finishAndReleaseAll();
        ch2.finishAndReleaseAll();
    }

    @Test
    void wsProtoCodecDecodesFromNioBuffer() {
        IMessageWrap<Object> w = wrap();
        byte[] bytes = ProtoMessageMapper.toProto(w).toByteArray();

        EmbeddedChannel ch = new EmbeddedChannel(new ProtobufMessageHandler());
        ch.writeInbound(new BinaryWebSocketFrame(Unpooled.wrappedBuffer(bytes)));

        IMessageWrap<?> decoded = ch.readInbound();
        assertThat(decoded.getCode()).isEqualTo(1002);
        assertThat(decoded.getRequestId()).isEqualTo("req-1");
        ch.finishAndReleaseAll();
    }

    // ==================== WS json ====================

    @Test
    void wsJsonCodecWritesSharedBytesIdenticalToLegacyPath() {
        IMessageWrap<Object> w = wrap();

        EmbeddedChannel legacyCh = new EmbeddedChannel(new JsonMessageHandler());
        legacyCh.writeOutbound(w);
        TextWebSocketFrame legacyFrame = legacyCh.readOutbound();

        EmbeddedChannel ch = new EmbeddedChannel(new JsonMessageHandler());
        ch.writeOutbound(new EncodedDownlink(w));
        TextWebSocketFrame frame = ch.readOutbound();

        assertThat(frame.text()).isEqualTo(legacyFrame.text());

        legacyFrame.release();
        frame.release();
        legacyCh.finishAndReleaseAll();
        ch.finishAndReleaseAll();
    }

    @Test
    void wsJsonCodecDecodesFromByteStream() {
        IMessageWrap<Object> w = wrap();
        String json = JacksonUtil.toPlainJSONString(w);

        EmbeddedChannel ch = new EmbeddedChannel(new JsonMessageHandler());
        ch.writeInbound(new TextWebSocketFrame(json));

        IMessageWrap<?> decoded = ch.readInbound();
        assertThat(decoded.getCode()).isEqualTo(1002);
        assertThat(decoded.getRequestId()).isEqualTo("req-1");
        ch.finishAndReleaseAll();
    }

    // ==================== TCP proto ====================

    @Test
    void tcpProtoCodecRoundTripsSharedBytes() {
        IMessageWrap<Object> w = wrap();
        byte[] legacy = ProtoMessageMapper.toProto(w).toByteArray();

        EmbeddedChannel out = new EmbeddedChannel(new TcpProtobufMessageHandler());
        out.writeOutbound(new EncodedDownlink(w));
        ByteBuf encoded = out.readOutbound();
        assertThat(ByteBufUtil.getBytes(encoded)).isEqualTo(legacy);
        encoded.release();
        out.finishAndReleaseAll();

        EmbeddedChannel in = new EmbeddedChannel(new TcpProtobufMessageHandler());
        in.writeInbound(Unpooled.wrappedBuffer(legacy));
        IMessageWrap<?> decoded = in.readInbound();
        assertThat(decoded.getCode()).isEqualTo(1002);
        in.finishAndReleaseAll();
    }

    // ==================== TCP json ====================

    @Test
    void tcpJsonCodecRoundTripsSharedBytes() {
        IMessageWrap<Object> w = wrap();
        byte[] legacy = JacksonUtil.toPlainJSONString(w).getBytes(StandardCharsets.UTF_8);

        EmbeddedChannel out = new EmbeddedChannel(new TcpJsonMessageHandler());
        out.writeOutbound(new EncodedDownlink(w));
        ByteBuf encoded = out.readOutbound();
        assertThat(ByteBufUtil.getBytes(encoded)).isEqualTo(legacy);
        encoded.release();
        out.finishAndReleaseAll();

        EmbeddedChannel in = new EmbeddedChannel(new TcpJsonMessageHandler());
        in.writeInbound(Unpooled.wrappedBuffer(legacy));
        IMessageWrap<?> decoded = in.readInbound();
        assertThat(decoded.getCode()).isEqualTo(1002);
        assertThat(decoded.getRequestId()).isEqualTo("req-1");
        in.finishAndReleaseAll();
    }
}
