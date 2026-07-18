package com.xy.lucky.connect.netty;

import com.xy.lucky.connect.config.LogConstant;
import com.xy.lucky.connect.netty.process.impl.LoginProcess;
import com.xy.lucky.connect.netty.service.ChannelCleanupHelper;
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
 * 登录消息处理器
 * <p>
 * - 处理 REGISTER 类型的登录消息
 * - 连接断开时清理用户资源
 * <p>
 * 登录内含多次<b>阻塞 Redis</b>，因此下放到<b>虚拟线程</b>执行，避免占用 Netty EventLoop（平台线程）
 * 导致同 worker 上其它连接的握手/读被串行阻塞。EventLoop 只负责非阻塞 IO，阻塞业务交给虚拟线程——
 * 这是 Netty + 虚拟线程的正确分工。{@link LoginProcess#process} 内仅使用 channel 级线程安全操作
 * （attr / writeAndFlush / UserChannelMap），可安全在虚拟线程执行。
 */
@Slf4j(topic = LogConstant.Login)
@Component
@ChannelHandler.Sharable
public class LoginHandler extends SimpleChannelInboundHandler<IMessageWrap<Object>> {

    private static final AtomicLong REJECTED_LOGINS = new AtomicLong();

    private final LoginProcess loginProcess;

    private final ChannelCleanupHelper cleanupHelper;

    /** 注入名为 loginVirtualExecutor 的虚拟线程执行器。 */
    private final ExecutorService loginVirtualExecutor;

    public LoginHandler(LoginProcess loginProcess,
                        ChannelCleanupHelper cleanupHelper,
                        @Qualifier("loginVirtualExecutor") ExecutorService loginVirtualExecutor) {
        this.loginProcess = loginProcess;
        this.cleanupHelper = cleanupHelper;
        this.loginVirtualExecutor = loginVirtualExecutor;
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, IMessageWrap<Object> message) {
        int code = message.getCode();

        if (code == IMessageType.REGISTER.getCode()) {
            // 下放到虚拟线程：登录的阻塞 Redis 不再卡住 EventLoop。
            // IMessageWrap 非引用计数对象，SimpleChannelInboundHandler 的自动 release 为 no-op，跨线程使用安全。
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
        } else {
            // 登录完成后的业务消息继续交给后续 Handler（保持在 EventLoop 上，顺序语义不变）。
            ctx.fireChannelRead(message);
        }
    }

    @Override
    public void handlerRemoved(ChannelHandlerContext ctx) {
        String userId = cleanupHelper.getUserId(ctx);

        if (userId == null) {
            log.debug("handlerRemoved: 无绑定用户 channelId={}", ctx.channel().id().asShortText());
            return;
        }

        // 统一清理资源 (内存映射 + Redis 路由)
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
