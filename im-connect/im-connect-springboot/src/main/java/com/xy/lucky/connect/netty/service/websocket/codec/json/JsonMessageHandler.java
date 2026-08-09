package com.xy.lucky.connect.netty.service.websocket.codec.json;

import com.xy.lucky.connect.message.EncodedDownlink;
import com.xy.lucky.connect.utils.JacksonUtil;
import com.xy.lucky.core.model.IMessageWrap;
import io.netty.buffer.ByteBufInputStream;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import io.netty.handler.codec.http.websocketx.TextWebSocketFrame;
import io.netty.util.ReferenceCountUtil;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@ChannelHandler.Sharable
public class JsonMessageHandler extends ChannelDuplexHandler {

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
        if (!(msg instanceof TextWebSocketFrame frame)) {
            ctx.fireChannelRead(msg);
            return;
        }

        int payloadSize = frame.content().readableBytes();
        try {
            // 纯 JSON 收发（与 im-message MQ 载荷、proto 路径约定一致，避免类型化 WRAPPER_ARRAY 不匹配）。
            // 直接从 ByteBuf 字节流解析（Jackson UTF-8 流式 parser），省去整帧 String 物化。
            IMessageWrap<?> pojo = JacksonUtil.parsePlainObject(
                    new ByteBufInputStream(frame.content()), IMessageWrap.class);
            if (pojo == null) {
                log.warn("WebSocket JSON 解码结果为空: event=websocket.codec action=decode protocol=json status=failed channelId={} payloadSize={}",
                        ctx.channel().id().asShortText(), payloadSize);
                ctx.close();
                return;
            }
            ctx.fireChannelRead(pojo);
        } catch (Exception e) {
            log.warn("WebSocket JSON 解码失败: event=websocket.codec action=decode protocol=json status=failed channelId={} payloadSize={} reason={}",
                    ctx.channel().id().asShortText(), payloadSize, e.getMessage(), e);
            ctx.writeAndFlush(new TextWebSocketFrame("{\"code\":-1,\"message\":\"invalid json frame\"}"))
                    .addListener(ChannelFutureListener.CLOSE);
        } finally {
            ReferenceCountUtil.release(frame);
        }
    }

    @Override
    public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
        // 扇出共享编码：UTF-8 字节只编码一次，逐通道零拷贝装帧（TextWebSocketFrame 直接持 ByteBuf）。
        if (msg instanceof EncodedDownlink shared) {
            byte[] bytes = shared.jsonBytes();
            if (bytes == null) {
                // 编码失败即丢弃（已持久化，客户端按 sequence 补齐），不能把 POJO 下传给 WS 编码器
                log.error("WebSocket JSON 共享编码失败，丢弃该通道本次下行: event=websocket.codec action=encode protocol=json status=failed channelId={} requestId={}",
                        ctx.channel().id().asShortText(), shared.wrap().getRequestId());
                promise.trySuccess();
                return;
            }
            ctx.write(new TextWebSocketFrame(Unpooled.wrappedBuffer(bytes)), promise);
            return;
        }
        if (!(msg instanceof IMessageWrap<?> imMsg)) {
            ctx.write(msg, promise);
            return;
        }
        try {
            ctx.write(new TextWebSocketFrame(JacksonUtil.toPlainJSONString(imMsg)), promise);
        } catch (Exception e) {
            log.error("WebSocket JSON 编码失败: event=websocket.codec action=encode protocol=json status=failed channelId={} reason={}",
                    ctx.channel().id().asShortText(), e.getMessage(), e);
            ctx.write(msg, promise); // 或丢弃，根据业务
        }
    }
}
