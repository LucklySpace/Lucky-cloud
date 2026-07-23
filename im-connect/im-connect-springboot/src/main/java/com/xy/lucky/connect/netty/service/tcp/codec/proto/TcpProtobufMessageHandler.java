package com.xy.lucky.connect.netty.service.tcp.codec.proto;

import com.xy.lucky.connect.config.LogConstant;
import com.xy.lucky.connect.domain.proto.IMessageProto;
import com.xy.lucky.connect.utils.ProtoMessageMapper;
import com.xy.lucky.core.model.IMessageWrap;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import lombok.extern.slf4j.Slf4j;

/**
 * TCP Protobuf 消息编解码处理器。
 */
@Slf4j(topic = LogConstant.Netty)
@ChannelHandler.Sharable
public class TcpProtobufMessageHandler extends ChannelDuplexHandler {

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
        if (!(msg instanceof ByteBuf buf)) {
            ctx.fireChannelRead(msg);
            return;
        }

        try {
            byte[] bytes = new byte[buf.readableBytes()];
            buf.getBytes(buf.readerIndex(), bytes);
            IMessageProto.IMessageWrap proto = IMessageProto.IMessageWrap.parseFrom(bytes);
            ctx.fireChannelRead(ProtoMessageMapper.toPojo(proto));
        } catch (Exception e) {
            log.warn("TCP Protobuf 解码失败，关闭连接: {}", e.getMessage());
            ctx.close();
        } finally {
            buf.release();
        }
    }

    @Override
    public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
        if (!(msg instanceof IMessageWrap<?> imMsg)) {
            ctx.write(msg, promise);
            return;
        }

        try {
            ByteBuf buf = Unpooled.wrappedBuffer(ProtoMessageMapper.toProto(imMsg).toByteArray());
            ctx.write(buf, promise);
        } catch (Exception e) {
            log.warn("TCP Protobuf 编码失败: {}", e.getMessage());
            ctx.write(msg, promise);
        }
    }

}
