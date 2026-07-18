package com.xy.lucky.connect.netty;

import com.xy.lucky.connect.config.LogConstant;
import com.xy.lucky.connect.netty.process.impl.HeartBeatProcess;
import com.xy.lucky.connect.netty.service.HeartbeatTimeoutWheel;
import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.core.model.IMessageWrap;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 心跳消息处理器
 * <p>
 * - 处理 HEART_BEAT_PING 类型的心跳消息
 * - 为任意有效入站消息续期；超时判定统一由全局 HeartbeatTimeoutWheel 执行
 * - 非心跳消息传递给下一个 Handler
 */
@Slf4j(topic = LogConstant.HeartBeat)
@Component
@ChannelHandler.Sharable
@RequiredArgsConstructor
public class HeartBeatHandler extends SimpleChannelInboundHandler<IMessageWrap<Object>> {

    private final HeartBeatProcess heartBeatProcess;

    private final HeartbeatTimeoutWheel heartbeatTimeoutWheel;

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, IMessageWrap<Object> message) {
        heartbeatTimeoutWheel.renew(ctx.channel());

        int code = message.getCode();

        if (code == IMessageType.HEART_BEAT_PING.getCode()) {
            try {
                heartBeatProcess.process(ctx, message);
            } catch (Throwable t) {
                log.error("心跳处理异常: channelId={}, error={}", ctx.channel().id().asShortText(), t.getMessage(), t);
            }
        } else {
            // 非心跳消息，传递给下一个 Handler
            ctx.fireChannelRead(message);
        }
    }

}
