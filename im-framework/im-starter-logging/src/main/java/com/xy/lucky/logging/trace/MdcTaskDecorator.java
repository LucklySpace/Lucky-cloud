package com.xy.lucky.logging.trace;

import org.springframework.core.task.TaskDecorator;

/**
 * Spring 执行器/调度器的 MDC 传播装饰器。
 *
 * <p>由 {@link MdcExecutorBeanPostProcessor} 自动设到所有 {@code ThreadPoolTaskExecutor}/
 * {@code ThreadPoolTaskScheduler}/{@code ConcurrentTaskExecutor} 上——@Async、@Scheduled 等经这些
 * 执行器提交的任务,自动带上提交线程的链路上下文(见 {@link TraceContext#wrap(Runnable)})。
 */
public class MdcTaskDecorator implements TaskDecorator {

    @Override
    public Runnable decorate(Runnable runnable) {
        return TraceContext.wrap(runnable);
    }
}
