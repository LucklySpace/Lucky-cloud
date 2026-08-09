package com.xy.lucky.connect.netty;

import com.xy.lucky.connect.config.LogConstant;
import com.xy.lucky.connect.netty.process.impl.HeartBeatProcess;
import com.xy.lucky.connect.netty.process.impl.LoginProcess;
import com.xy.lucky.connect.netty.service.ChannelCleanupHelper;
import com.xy.lucky.connect.netty.service.ConnectionHeartbeatState;
import com.xy.lucky.connect.netty.service.HeartbeatTimeoutWheel;
import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.core.model.IMessageWrap;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 心跳 + 登录合并处理器（每连接省 1 个 pipeline context ≈ 56B，30w 连接 ≈ 1.7GB 堆）。
 *
 * <p>合并前为 HeartBeatHandler + LoginHandler 两个 handler，职责与异常语义完全等价：
 * <ul>
 *   <li>任意入站消息先续期心跳超时轮（原 HeartBeatHandler#channelRead0 首行语义）</li>
 *   <li>code=HEART_BEAT_PING → HeartBeatProcess（原 HeartBeatHandler）</li>
 *   <li>code=REGISTER → 下放虚拟线程 LoginProcess（原 LoginHandler，含并发上限拒绝）</li>
 *   <li>其余 → 透传给下游 ClientInboundMessageHandler</li>
 * </ul>
 * handlerRemoved/exceptionCaught 保留原 LoginHandler 的清理语义（ChannelCleanupHelper）。
 */
@Slf4j(topic = LogConstant.HeartBeat)
@Component
@ChannelHandler.Sharable
public class HeartbeatLoginHandler extends SimpleChannelInboundHandler<IMessageWrap<Object>> {

    private static final AtomicLong REJECTED_LOGINS = new AtomicLong();

    private final HeartBeatProcess heartBeatProcess;
    private final HeartbeatTimeoutWheel heartbeatTimeoutWheel;
    private final LoginProcess loginProcess;
    private final ChannelCleanupHelper cleanupHelper;

    /** 注入名为 loginVirtualExecutor 的虚拟线程执行器（登录内多次阻塞 Redis）。 */
    private final ExecutorService loginVirtualExecutor;

    public HeartbeatLoginHandler(HeartBeatProcess heartBeatProcess,
                                 HeartbeatTimeoutWheel heartbeatTimeoutWheel,
                                 LoginProcess loginProcess,
                                 ChannelCleanupHelper cleanupHelper,
                                 @Qualifier("loginVirtualExecutor") ExecutorService loginVirtualExecutor) {
        this.heartBeatProcess = heartBeatProcess;
        this.heartbeatTimeoutWheel = heartbeatTimeoutWheel;
        this.loginProcess = loginProcess;
        this.cleanupHelper = cleanupHelper;
        this.loginVirtualExecutor = loginVirtualExecutor;
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, IMessageWrap<Object> message) {
        // 任意有效入站消息续期；超时判定统一由全局 HeartbeatTimeoutWheel 执行
        heartbeatTimeoutWheel.renew(ctx.channel());

        int code = message.getCode();
        if (code == IMessageType.HEART_BEAT_PING.getCode()) {
            try {
                heartBeatProcess.process(ctx, message);
            } catch (Throwable t) {
                log.error("心跳处理异常: channelId={}, error={}", ctx.channel().id().asShortText(), t.getMessage(), t);
            }
            return;
        }

        if (code == IMessageType.REGISTER.getCode()) {
            // 登录的阻塞 Redis 下放虚拟线程，避免卡住 EventLoop（原 LoginHandler 语义）
            try {
                loginVirtualExecutor.execute(() -> {
                    try {
                        if (!ctx.channel().isActive()) {
                            return;
                        }
                        loginProcess.process(ctx, message);
                    } catch (Throwable t) {
                        log.error("登录处理异常: channelId={}, error={}", ctx.channel().id().asShortText(), t.getMessage(), t);
                        ctx.close();
                    }
                });
            } catch (RejectedExecutionException rejected) {
                long total = REJECTED_LOGINS.incrementAndGet();
                if (total <= 10 || total % 1000 == 0) {
                    log.warn("登录并发已达上限，快速拒绝: rejected={}, channelId={}",
                            total, ctx.channel().id().asShortText());
                }
                ctx.close();
            }
            return;
        }

        // 非心跳/登录消息，传递给下游业务 Handler
        ctx.fireChannelRead(message);
    }

    @Override
    public void channelInactive(ChannelHandlerContext ctx) {
        ctx.fireChannelInactive();
    }

    @Override
    public void handlerRemoved(ChannelHandlerContext ctx) {
        String userId = cleanupHelper.getUserId(ctx);
        if (userId == null) {
            log.debug("handlerRemoved: 无绑定用户 channelId={}", ctx.channel().id().asShortText());
            return;
        }
        // 统一清理资源（内存映射 + Redis 路由）
        cleanupHelper.cleanup(ctx, "handlerRemoved", false);
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        String userId = cleanupHelper.getUserId(ctx);
        log.error("业务通信异常: userId={}, channelId={}, error={}", userId, ctx.channel().id().asShortText(), cause.getMessage());
        // 异常时清理资源并关闭连接
        cleanupHelper.cleanup(ctx, "exceptionCaught", true);
    }
}
