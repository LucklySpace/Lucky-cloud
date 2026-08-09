package com.xy.lucky.connect.netty;

import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelPipeline;
import io.netty.handler.codec.http.websocketx.WebSocketServerProtocolHandler;
import lombok.extern.slf4j.Slf4j;

/** WebSocket 升级完成后移除只服务于 HTTP 握手的 handler，降低长连接常驻 Pipeline 开销。 */
@Slf4j
@ChannelHandler.Sharable
public final class WebSocketPostHandshakeHandler extends ChannelInboundHandlerAdapter {

    public static final WebSocketPostHandshakeHandler INSTANCE = new WebSocketPostHandshakeHandler();

    private WebSocketPostHandshakeHandler() {
    }

    @Override
    public void userEventTriggered(ChannelHandlerContext ctx, Object evt) throws Exception {
        ctx.fireUserEventTriggered(evt);
        if (evt instanceof WebSocketServerProtocolHandler.HandshakeComplete) {
            ChannelPipeline pipeline = ctx.pipeline();
            removeIfPresent(pipeline, "aggregator");
            removeIfPresent(pipeline, "http-codec");
            removeIfPresent(pipeline, "health");
            removeIfPresent(pipeline, ctx.name());
        }
    }

    private void removeIfPresent(ChannelPipeline pipeline, String name) {
        if (pipeline.context(name) != null) {
            pipeline.remove(name);
        }
    }
}
