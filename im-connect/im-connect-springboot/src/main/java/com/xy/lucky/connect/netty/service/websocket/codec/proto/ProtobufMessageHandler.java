package com.xy.lucky.connect.netty.service.websocket.codec.proto;

import com.xy.lucky.connect.domain.proto.IMessageProto;
import com.xy.lucky.connect.utils.ProtoMessageMapper;
import com.xy.lucky.core.model.IMessageWrap;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import io.netty.handler.codec.http.websocketx.BinaryWebSocketFrame;
import io.netty.util.ReferenceCountUtil;
import lombok.extern.slf4j.Slf4j;


@Slf4j
@ChannelHandler.Sharable
public class ProtobufMessageHandler extends ChannelDuplexHandler {

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
        if (!(msg instanceof BinaryWebSocketFrame frame)) {
            ctx.fireChannelRead(msg);
            return;
        }

        try {
            IMessageProto.IMessageWrap proto =
                    IMessageProto.IMessageWrap.parseFrom(frame.content().nioBuffer());

            ctx.fireChannelRead(ProtoMessageMapper.toPojo(proto));
        } catch (Exception e) {
            log.warn("WebSocket Protobuf 解码失败，关闭连接: {}", e.getMessage());
            ctx.writeAndFlush(new BinaryWebSocketFrame(Unpooled.EMPTY_BUFFER))
                    .addListener(ChannelFutureListener.CLOSE);
        } finally {
            ReferenceCountUtil.release(frame);
        }
    }

    @Override
    public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
        if (msg instanceof IMessageWrap) {
            IMessageWrap imMsg = (IMessageWrap) msg;
            try {
                if (imMsg == null) {
                    ctx.write(msg, promise);
                    return;
                }

                byte[] bytes = ProtoMessageMapper.toProto(imMsg).toByteArray();
                BinaryWebSocketFrame frame = new BinaryWebSocketFrame(Unpooled.wrappedBuffer(bytes));
                ctx.write(frame, promise);
            } catch (Exception e) {
                log.error("Protobuf 编码失败", e);
                ctx.write(msg, promise); // 或丢弃，根据业务
            }
        } else {
            // 非 IMessageWrap，直接 forward
            ctx.write(msg, promise);
        }
    }
}
