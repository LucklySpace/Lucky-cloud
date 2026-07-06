package com.xy.lucky.auth.config;

import jakarta.annotation.PreDestroy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.core.task.TaskExecutor;
import org.springframework.scheduling.annotation.EnableAsync;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 线程池配置
 *
 * <p>使用 JDK 21 虚拟线程（Project Loom）作为全局默认异步执行器，
 * 适合高并发 I/O 密集场景（令牌持久化、端点刷新等），无需调优线程数。
 */
@Configuration
@EnableAsync
public class ThreadPoolConfig {

    private ExecutorService taskExecutor;

    /**
     * 基于虚拟线程的任务执行器
     *
     * <p>每个任务分配一个独立虚拟线程，线程命名规则为 {@code im-auth-vt-N}。
     * 标记为 {@code @Primary}，使其成为框架自动注入的默认执行器。
     *
     * @return 虚拟线程 TaskExecutor
     */
    @Bean
    @Primary
    public TaskExecutor taskExecutor() {
        this.taskExecutor = Executors.newThreadPerTaskExecutor(
                Thread.ofVirtual().name("im-auth-vt-", 0).factory()
        );
        return this.taskExecutor::execute;
    }

    /**
     * 应用关闭时优雅释放线程池资源。
     */
    @PreDestroy
    public void shutdown() {
        if (taskExecutor != null && !taskExecutor.isShutdown()) {
            taskExecutor.shutdown();
        }
    }
}
