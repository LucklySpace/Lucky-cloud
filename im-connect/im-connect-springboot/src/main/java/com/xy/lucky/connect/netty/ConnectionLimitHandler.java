package com.xy.lucky.connect.netty;

import com.xy.lucky.connect.config.LogConstant;
import com.xy.lucky.connect.config.properties.NettyProperties;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 过载保护：单节点最大连接数护栏（放在管线首位）。
 * <p>
 * 在 TCP 连接建立（channelActive）即计数并校验：超过 {@link NettyProperties#getMaxConnections()}
 * 时立即关闭新连接，<b>在握手/鉴权之前</b>就拒绝，避免过载把节点拖到 OOM/fd 耗尽而整体不可用。
 * maxConnections=0 表示不限制。计数用 channel 的 closeFuture 精确 -1，保证增减配平、不会计数漂移。
 */
@Slf4j(topic = LogConstant.Netty)
@Component
@ChannelHandler.Sharable
@RequiredArgsConstructor
public class ConnectionLimitHandler extends ChannelInboundHandlerAdapter {

    private final NettyProperties nettyProperties;

    private final AtomicInteger current = new AtomicInteger();

    private final AtomicLong rejected = new AtomicLong();

    @Override
    public void channelActive(ChannelHandlerContext ctx) {
        int now = current.incrementAndGet();
        // 连接关闭时精确 -1（无论是被拒绝关闭还是正常断开，closeFuture 只触发一次）
        ctx.channel().closeFuture().addListener(f -> current.decrementAndGet());

        int max = nettyProperties.getMaxConnections();
        if (max > 0 && now > max) {
            long rejectNo = rejected.incrementAndGet();
            if (rejectNo <= 10 || rejectNo % 1000 == 0) {
                log.warn("连接数达上限({})，拒绝新连接: current={}, rejected={}, remote={}",
                        max, now, rejectNo, ctx.channel().remoteAddress());
            }
            ctx.close();
            return;
        }
        ctx.fireChannelActive();
        // 连接上限只在 channelActive 生效；监听器已挂到 closeFuture，移除 Pipeline context 可节省每连接常驻内存。
        if (ctx.pipeline().context(this) != null) {
            ctx.pipeline().remove(this);
        }
    }

    /**
     * 当前在线（含未完成握手的）连接数，供监控/诊断。
     */
    public int getCurrentConnections() {
        return current.get();
    }

    public long getRejectedConnections() {
        return rejected.get();
    }
}
