package com.xy.lucky.lbs.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;

/**
 * 位置历史落库的异步执行器。
 *
 * <p>历史记录是冷数据、可丢：用有界池 + Discard 策略把写入移出请求线程，既不阻塞上报（保 QPS），
 * 过载时也只丢历史、绝不把 {@code TaskRejectedException} 抛回请求。默认的 {@code SimpleAsyncTaskExecutor}
 * 每任务起一条线程，高并发上报会线程爆炸，故显式定义。</p>
 */
@Configuration
public class LbsAsyncConfig {

    @Bean("lbsHistoryExecutor")
    public Executor lbsHistoryExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(10000);
        executor.setThreadNamePrefix("lbs-history-");
        // 队列满即丢弃最新历史（冷数据可丢），不回压请求线程
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.DiscardPolicy());
        executor.initialize();
        return executor;
    }
}
