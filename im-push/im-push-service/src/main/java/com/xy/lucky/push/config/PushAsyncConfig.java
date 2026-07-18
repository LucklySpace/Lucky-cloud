package com.xy.lucky.push.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;

@Configuration
public class PushAsyncConfig {

    @Bean("pushDispatchExecutor")
    public Executor pushDispatchExecutor(PushProperties properties) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(Math.max(1, properties.getWorkerCoreSize()));
        executor.setMaxPoolSize(Math.max(properties.getWorkerCoreSize(), properties.getWorkerMaxSize()));
        executor.setQueueCapacity(Math.max(1000, properties.getWorkerQueueCapacity()));
        executor.setThreadNamePrefix("im-push-dispatch-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.initialize();
        return executor;
    }
}
