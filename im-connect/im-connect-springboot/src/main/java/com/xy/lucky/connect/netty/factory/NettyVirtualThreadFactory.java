package com.xy.lucky.connect.netty.factory;

import io.netty.util.concurrent.DefaultThreadFactory;

import java.lang.Thread.UncaughtExceptionHandler;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Netty EventLoop 线程工厂。
 * <p>
 * 说明：Netty EventLoop 是不让出的无限 {@code select} 循环，必须运行在专用<b>平台线程</b>上
 * （虚拟线程会把载体线程钉死，属反模式）。因此本工厂始终创建平台线程，类名中的 “Virtual”
 * 仅为历史命名，实际不使用虚拟线程（{@link #VIRTUAL_THREADS_SUPPORTED} 恒为 false）。
 * <ul>
 *   <li>AtomicLong 实现线程名全局唯一计数</li>
 *   <li>可配置前缀 / daemon / 优先级（优先级会真正应用到线程）</li>
 *   <li>UncaughtExceptionHandler 记录未捕获异常</li>
 * </ul>
 */
public class NettyVirtualThreadFactory extends DefaultThreadFactory {

    private static final boolean VIRTUAL_THREADS_SUPPORTED = false;

    private final String prefix;
    private final boolean daemon;
    private final int priority;
    private final AtomicLong counter = new AtomicLong(0);

    /**
     * 构造函数：默认使用虚拟线程前缀，非 daemon
     *
     * @param poolType 线程池类型（用于 Netty 兼容）
     * @param priority 线程优先级
     */
    public NettyVirtualThreadFactory(Class<?> poolType, int priority) {
        this(poolType, priority, "im-connect-virtual-thread-", false);
    }

    /**
     * 扩展构造函数：自定义前缀和 daemon 标志
     *
     * @param poolType 线程池类型
     * @param priority 线程优先级
     * @param prefix   线程名前缀（e.g., "Netty-VT-")
     * @param daemon   是否 daemon 线程
     */
    public NettyVirtualThreadFactory(Class<?> poolType, int priority, String prefix, boolean daemon) {
        super(poolType, priority);
        this.prefix = prefix != null ? prefix : "im-connect-virtual-thread-";
        this.daemon = daemon;
        this.priority = priority;
    }

    @Override
    protected Thread newThread(Runnable r, String name) {
        Runnable wrapped = () -> {
            try {
                r.run();
            } catch (Throwable t) {
                System.err.println("Uncaught exception in thread: " + Thread.currentThread().getName());
                t.printStackTrace();
            }
        };
        String threadName = prefix + name + "-" + counter.getAndIncrement();
        Thread t = new Thread(wrapped, threadName);
        t.setDaemon(daemon);
        // 应用配置的优先级（Netty EventLoop 通常用 MAX_PRIORITY 降低调度抖动）
        if (t.getPriority() != priority) {
            t.setPriority(priority);
        }
        t.setUncaughtExceptionHandler(new LoggingUncaughtExceptionHandler());
        return t;
    }

    /**
     * 自定义未捕获异常处理器：记录日志，便于问题诊断
     */
    private static class LoggingUncaughtExceptionHandler implements UncaughtExceptionHandler {
        @Override
        public void uncaughtException(Thread t, Throwable e) {
            System.err.printf("Uncaught exception in thread %s: %s%n", t.getName(), e.getMessage());
            e.printStackTrace();
        }
    }
}
