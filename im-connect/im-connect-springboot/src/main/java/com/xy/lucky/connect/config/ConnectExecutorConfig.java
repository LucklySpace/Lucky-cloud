package com.xy.lucky.connect.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 连接层执行器配置。
 * <p>
 * <b>虚拟线程的正确用法</b>：Netty EventLoop 仍是平台线程（负责 socket IO 多路复用，不可虚拟化，
 * 否则会钉死载体线程）；而<b>长连接上的阻塞业务</b>（如登录时的多次同步 Redis 往返）下放到虚拟线程执行，
 * 使 EventLoop 不被阻塞、单 worker 可承载更多连接的并发登录。
 * <p>
 * 虚拟线程创建极廉价，无需池大小调优：每个在途登录一个虚拟线程，阻塞在 Redis 上时自动从载体线程卸载。
 */
@Slf4j
@Configuration
public class ConnectExecutorConfig {

    /**
     * 登录等“每连接一次性阻塞业务”的虚拟线程执行器。
     * <p>由 Spring 在容器关闭时调用其 {@code shutdown}（推断的销毁方法）。
     */
    @Bean(destroyMethod = "shutdown")
    public ExecutorService loginVirtualExecutor() {
        log.info("创建登录虚拟线程执行器 (newThreadPerTaskExecutor / virtual)");
        return Executors.newThreadPerTaskExecutor(
                Thread.ofVirtual().name("im-connect-login-vt-", 0).factory());
    }
}
