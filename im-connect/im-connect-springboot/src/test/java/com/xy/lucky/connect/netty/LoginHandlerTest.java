package com.xy.lucky.connect.netty;

import com.xy.lucky.connect.netty.process.impl.LoginProcess;
import com.xy.lucky.connect.netty.service.ChannelCleanupHelper;
import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.core.model.IMessageWrap;
import io.netty.channel.embedded.EmbeddedChannel;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

/**
 * {@link LoginHandler} 虚拟线程下放测试：
 * REGISTER 登录在<b>虚拟线程</b>上执行(阻塞 Redis 不占 EventLoop);非登录消息仍在 EventLoop 上向后传递。
 */
class LoginHandlerTest {

    @Test
    void registerMessage_isOffloadedToVirtualThread() throws Exception {
        LoginProcess loginProcess = mock(LoginProcess.class);
        ChannelCleanupHelper cleanup = mock(ChannelCleanupHelper.class);
        ExecutorService vexec = Executors.newVirtualThreadPerTaskExecutor();

        AtomicBoolean ranOnVirtual = new AtomicBoolean(false);
        CountDownLatch done = new CountDownLatch(1);
        doAnswer(inv -> {
            ranOnVirtual.set(Thread.currentThread().isVirtual());
            done.countDown();
            return null;
        }).when(loginProcess).process(any(), any());

        EmbeddedChannel ch = new EmbeddedChannel(new LoginHandler(loginProcess, cleanup, vexec));
        ch.writeInbound(IMessageWrap.builder().code(IMessageType.REGISTER.getCode()).requestId("r1").build());

        assertThat(done.await(3, TimeUnit.SECONDS)).as("登录应被异步执行").isTrue();
        assertThat(ranOnVirtual).as("登录应运行在虚拟线程上").isTrue();
        verify(loginProcess, timeout(1000)).process(any(), any());

        vexec.shutdown();
    }

    @Test
    void nonRegisterMessage_passesThroughOnEventLoop() throws Exception {
        LoginProcess loginProcess = mock(LoginProcess.class);
        ChannelCleanupHelper cleanup = mock(ChannelCleanupHelper.class);
        ExecutorService vexec = Executors.newVirtualThreadPerTaskExecutor();

        EmbeddedChannel ch = new EmbeddedChannel(new LoginHandler(loginProcess, cleanup, vexec));
        IMessageWrap<Object> msg = IMessageWrap.builder()
                .code(IMessageType.SINGLE_MESSAGE.getCode()).requestId("r2").build();
        ch.writeInbound(msg);

        Object fired = ch.readInbound();
        assertThat(fired).as("非登录消息应原样向后传递").isSameAs(msg);
        verify(loginProcess, never()).process(any(), any());

        vexec.shutdown();
    }
}
