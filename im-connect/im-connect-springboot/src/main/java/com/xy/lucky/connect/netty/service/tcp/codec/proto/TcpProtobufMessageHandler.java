package com.xy.lucky.connect.netty.service.tcp.codec.proto;

import com.xy.lucky.connect.config.LogConstant;
import com.xy.lucky.connect.domain.proto.IMessageProto;
import com.xy.lucky.connect.message.EncodedDownlink;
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
            // 直接从 ByteBuf 的 nioBuffer 解析，省去整帧 byte[] 拷贝（与 WS proto 路径一致）
            IMessageProto.IMessageWrap proto = IMessageProto.IMessageWrap.parseFrom(buf.nioBuffer());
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
        // 扇出共享编码：字节只编码一次，逐通道零拷贝装帧（LengthFieldPrepender 仅前置长度头，不改共享字节）
        if (msg instanceof EncodedDownlink shared) {
            try {
                ctx.write(Unpooled.wrappedBuffer(shared.protoBytes()), promise);
            } catch (Exception e) {
                // 编码失败即丢弃（已持久化，客户端按 sequence 补齐），POJO 下传会被帧编码器拒绝
                log.error("TCP Protobuf 共享编码失败，丢弃该通道本次下行: requestId={}", shared.wrap().getRequestId(), e);
                promise.trySuccess();
            }
            return;
        }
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
