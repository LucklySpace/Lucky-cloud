package com.xy.lucky.connect.config;

import com.xy.lucky.connect.config.properties.NettyProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;
import java.util.concurrent.AbstractExecutorService;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.Semaphore;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** 连接层阻塞任务执行器：阻塞工作不占用 Netty EventLoop，且所有入口都有明确容量上限。 */
@Slf4j
@Configuration
public class ConnectExecutorConfig {

    @Bean(destroyMethod = "shutdown")
    public ExecutorService loginVirtualExecutor(NettyProperties properties) {
        int maxConcurrency = Math.max(1, properties.getMaxConcurrentLogins());
        log.info("创建有界登录虚拟线程执行器: maxConcurrency={}", maxConcurrency);
        return new BoundedVirtualThreadExecutor(maxConcurrency);
    }

    @Bean(name = "routeCleanupExecutor", destroyMethod = "shutdown")
    public ExecutorService routeCleanupExecutor(NettyProperties properties) {
        int threads = Math.max(1, properties.getRouteCleanupThreads());
        int queueCapacity = Math.max(64, properties.getRouteCleanupQueueCapacity());
        log.info("创建 Redis 路由清理执行器: threads={}, queueCapacity={}", threads, queueCapacity);
        return new ThreadPoolExecutor(
                threads,
                threads,
                0L,
                TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(queueCapacity),
                Thread.ofPlatform().daemon(true).name("im-connect-route-cleanup-", 0).factory(),
                new ThreadPoolExecutor.AbortPolicy());
    }

    /**
     * 虚拟线程依然占用堆和后端连接等待节点。用非阻塞信号量限制在途登录，
     * 不建立无界队列，也不让拒绝任务回落到 EventLoop 执行。
     */
    static final class BoundedVirtualThreadExecutor extends AbstractExecutorService {
        private final ExecutorService delegate = Executors.newThreadPerTaskExecutor(
                Thread.ofVirtual().name("im-connect-login-vt-", 0).factory());
        private final Semaphore permits;

        BoundedVirtualThreadExecutor(int maxConcurrency) {
            this.permits = new Semaphore(maxConcurrency);
        }

        @Override
        public void execute(Runnable command) {
            if (!permits.tryAcquire()) {
                throw new RejectedExecutionException("too many concurrent login tasks");
            }
            try {
                delegate.execute(() -> {
                    try {
                        command.run();
                    } finally {
                        permits.release();
                    }
                });
            } catch (RuntimeException e) {
                permits.release();
                throw e;
            }
        }

        @Override
        public void shutdown() {
            delegate.shutdown();
        }

        @Override
        public List<Runnable> shutdownNow() {
            return delegate.shutdownNow();
        }

        @Override
        public boolean isShutdown() {
            return delegate.isShutdown();
        }

        @Override
        public boolean isTerminated() {
            return delegate.isTerminated();
        }

        @Override
        public boolean awaitTermination(long timeout, TimeUnit unit) throws InterruptedException {
            return delegate.awaitTermination(timeout, unit);
        }
    }
}
