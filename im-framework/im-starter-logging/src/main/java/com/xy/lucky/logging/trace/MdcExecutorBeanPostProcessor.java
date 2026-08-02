package com.xy.lucky.logging.trace;

import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.context.ApplicationListener;
import org.springframework.core.task.TaskDecorator;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.concurrent.ConcurrentTaskExecutor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

import java.util.concurrent.Executor;

/**
 * 给全部执行器 Bean 自动接上 MDC 链路传播——业务零改,{@code im-starter-logging} 所在的每个服务都生效。
 *
 * <p>两类分开处理:
 * <ul>
 *   <li><b>Spring 执行器/调度器</b>({@code ThreadPoolTaskExecutor}/{@code ThreadPoolTaskScheduler}/
 *       {@code ConcurrentTaskExecutor}):在 init <b>前</b>设 {@link MdcTaskDecorator}(同一 Bean、
 *       零类型变化);必须早于 afterPropertiesSet(建池时才读 decorator)。</li>
 *   <li><b>原生 JDK 执行器</b>({@link Executor}/{@code ExecutorService}/{@code ScheduledExecutorService}):
 *       在 init <b>后</b>用 {@link MdcExecutors} 包成传播代理返回。</li>
 * </ul>
 * 安全性:已确认全仓无「按具体执行器类型注入」或「对注入的执行器调 getQueue/getActiveCount 等池专有方法」,
 * 故用代理替换 Bean 不会破坏调用方;生命周期方法(shutdown/close/awaitTermination)由代理透传。
 */
public class MdcExecutorBeanPostProcessor implements BeanPostProcessor {

    private final TaskDecorator decorator = new MdcTaskDecorator();

    @Override
    public Object postProcessBeforeInitialization(Object bean, String beanName) {
        if (bean instanceof ThreadPoolTaskExecutor executor) {
            executor.setTaskDecorator(decorator);
        } else if (bean instanceof ThreadPoolTaskScheduler scheduler) {
            scheduler.setTaskDecorator(decorator);
        } else if (bean instanceof ConcurrentTaskExecutor concurrent) {
            concurrent.setTaskDecorator(decorator);
        }
        return bean;
    }

    @Override
    public Object postProcessAfterInitialization(Object bean, String beanName) {
        // Spring 执行器已在 before 阶段装饰,跳过,避免双重包装
        if (bean instanceof ThreadPoolTaskExecutor
                || bean instanceof ThreadPoolTaskScheduler
                || bean instanceof ConcurrentTaskExecutor
                || bean instanceof TaskScheduler
                || bean instanceof ApplicationListener<?>) {
            return bean;
        }
        if (bean instanceof Executor executor) {
            return MdcExecutors.wrap(executor);
        }
        return bean;
    }
}
