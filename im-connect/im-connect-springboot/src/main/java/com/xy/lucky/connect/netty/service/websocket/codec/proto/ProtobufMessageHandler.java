package com.xy.lucky.connect.netty.service.websocket.codec.proto;

import com.xy.lucky.connect.domain.proto.IMessageProto;
import com.xy.lucky.connect.message.EncodedDownlink;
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
        // 扇出共享编码：字节已（或将被一次性）编码缓存，逐通道仅做零拷贝装帧。
        // 服务端→客户端 WS 帧不做掩码，wrappedBuffer 共享底层数组安全。
        if (msg instanceof EncodedDownlink shared) {
            try {
                ctx.write(new BinaryWebSocketFrame(Unpooled.wrappedBuffer(shared.protoBytes())), promise);
            } catch (Exception e) {
                // 编码失败即丢弃（消息已在 im-message 持久化，客户端按 sequence 补齐）；
                // 不能把 POJO 继续下传——WS 编码器不认，会 exceptionCaught 误伤连接。
                log.error("Protobuf 共享编码失败，丢弃该通道本次下行: requestId={}", shared.wrap().getRequestId(), e);
                promise.trySuccess();
            }
            return;
        }
        if (!(msg instanceof IMessageWrap<?> imMsg)) {
            ctx.write(msg, promise);
            return;
        }
        try {
            byte[] bytes = ProtoMessageMapper.toProto(imMsg).toByteArray();
            ctx.write(new BinaryWebSocketFrame(Unpooled.wrappedBuffer(bytes)), promise);
        } catch (Exception e) {
            log.error("Protobuf 编码失败", e);
            ctx.write(msg, promise); // 或丢弃，根据业务
        }
    }
}
