package com.xy.lucky.connect.netty.service.tcp.codec.proto;

import com.xy.lucky.connect.netty.service.tcp.codec.MessageCodec;
import com.xy.lucky.core.model.IMessageWrap;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.MessageToMessageEncoder;

import java.util.List;

/**
 * Protobuf 编码器。编码实现下沉到 {@link MessageCodec}，与广播（编码一次多通道复用）路径共用同一份逻辑。
 */
public class ProtobufMessageEncoder extends MessageToMessageEncoder<IMessageWrap<?>> {

    @Override
    protected void encode(ChannelHandlerContext ctx, IMessageWrap<?> msg, List<Object> out) throws Exception {
        // pipeline 已有 LengthFieldPrepender，会在最终写出前自动添加长度
        out.add(Unpooled.wrappedBuffer(MessageCodec.encodeProto(msg)));
    }
}
