package com.xy.lucky.connect.netty.factory;

import io.netty.channel.EventLoopGroup;
import io.netty.channel.epoll.Epoll;
import io.netty.channel.epoll.EpollEventLoopGroup;
import io.netty.channel.epoll.EpollServerSocketChannel;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.ServerSocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;

import java.util.concurrent.ThreadFactory;

public class NettyEventLoopFactory {

    private static final String NETTY_EPOLL_ENABLE_KEY = "netty.epoll.enable";
    private static final String OS_NAME_KEY = "os.name";
    private static final String OS_LINUX_PREFIX = "linux";

    // EPOLL 是否已启用
    private static final boolean IS_EPOLL_ENABLED;

    // 是否 Linux
    private static final boolean IS_LINUX;

    static {
        String osName = System.getProperty(OS_NAME_KEY);
        IS_LINUX = osName != null && osName.toLowerCase().contains(OS_LINUX_PREFIX);

        // 生产默认：Linux 且 epoll 可用时自动启用原生 transport（比 NIO 更高吞吐、更低延迟、支持边缘触发/SO_REUSEPORT）。
        // 仅当显式 -Dnetty.epoll.enable=false 时才回退 NIO。非 Linux 环境 Epoll.isAvailable() 恒 false，自然走 NIO。
        String epollProp = System.getProperty(NETTY_EPOLL_ENABLE_KEY);
        boolean explicitlyDisabled = "false".equalsIgnoreCase(epollProp);
        IS_EPOLL_ENABLED = IS_LINUX && Epoll.isAvailable() && !explicitlyDisabled;
    }

    /**
     * 创建 EventLoopGroup，内部线程使用虚拟线程创建（通过 VirtualThreadFactory）
     *
     * @param threads 线程数
     * @return EventLoopGroup 实例
     */
    public static EventLoopGroup eventLoopGroup(int threads) {
        return eventLoopGroup(threads, 80);
    }

    public static EventLoopGroup eventLoopGroup(int threads, int ioRatio) {
        // 使用自定义的 VirtualThreadFactory 来构造 EventLoopGroup
        ThreadFactory threadFactory = new NettyVirtualThreadFactory(
                IS_EPOLL_ENABLED ? EpollEventLoopGroup.class : NioEventLoopGroup.class,
                Thread.NORM_PRIORITY
        );
        int normalizedIoRatio = Math.max(50, Math.min(100, ioRatio));
        if (IS_EPOLL_ENABLED) {
            EpollEventLoopGroup group = new EpollEventLoopGroup(threads, threadFactory);
            group.setIoRatio(normalizedIoRatio);
            return group;
        }
        NioEventLoopGroup group = new NioEventLoopGroup(threads, threadFactory);
        group.setIoRatio(normalizedIoRatio);
        return group;
    }


    /**
     * 根据当前环境选择合适的 ServerSocketChannel 类
     *
     * @return ServerSocketChannel 的 Class 对象
     */
    public static Class<? extends ServerSocketChannel> serverSocketChannelClass() {
        return IS_EPOLL_ENABLED ? EpollServerSocketChannel.class : NioServerSocketChannel.class;
    }

    public static boolean isEpollEnabled() {
        return IS_EPOLL_ENABLED;
    }
}
