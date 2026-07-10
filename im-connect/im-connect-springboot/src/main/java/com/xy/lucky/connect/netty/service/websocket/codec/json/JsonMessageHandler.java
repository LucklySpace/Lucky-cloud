package com.xy.lucky.connect.netty.service.websocket.codec.json;

import com.xy.lucky.connect.utils.JacksonUtil;
import com.xy.lucky.core.model.IMessageWrap;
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

        try {
            // 纯 JSON 收发（与 im-message MQ 载荷、proto 路径约定一致，避免类型化 WRAPPER_ARRAY 不匹配）
            IMessageWrap<?> pojo = JacksonUtil.parsePlainObject(frame.text(), IMessageWrap.class);
            if (pojo == null) {
                log.warn("WebSocket JSON 解码结果为空，关闭连接");
                ctx.close();
                return;
            }
            ctx.fireChannelRead(pojo);
        } catch (Exception e) {
            log.warn("WebSocket JSON 解码失败，关闭连接: {}", e.getMessage());
            ctx.writeAndFlush(new TextWebSocketFrame("{\"code\":-1,\"message\":\"invalid json frame\"}"))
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
                String json = JacksonUtil.toPlainJSONString(imMsg);
                TextWebSocketFrame frame = new TextWebSocketFrame(json);
                ctx.write(frame, promise);
            } catch (Exception e) {
                log.error("JSON 编码失败", e);
                ctx.write(msg, promise); // 或丢弃，根据业务
            }
        } else {
            // 非 IMessageWrap，直接 forward
            ctx.write(msg, promise);
        }
    }
}
