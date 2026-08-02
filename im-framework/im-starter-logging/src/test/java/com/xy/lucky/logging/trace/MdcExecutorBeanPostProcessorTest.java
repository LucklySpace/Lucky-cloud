package com.xy.lucky.logging.trace;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.context.ApplicationListener;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.core.task.TaskExecutor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * BPP 让「所有执行器 Bean」自动传播 MDC:原生 ExecutorService 被包成代理、Spring 执行器被挂装饰器,
 * 两条路径提交的任务都能看到提交线程的 traceId——这是「服务内异步不丢链路」的核心断言。
 */
class MdcExecutorBeanPostProcessorTest {

    private final MdcExecutorBeanPostProcessor bpp = new MdcExecutorBeanPostProcessor();

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    @Test
    void wrapsRawExecutorServiceSoTaskSeesCallerTraceId() throws Exception {
        ExecutorService raw = Executors.newSingleThreadExecutor();
        try {
            Object processed = bpp.postProcessAfterInitialization(raw, "someExecutor");
            assertThat(processed).isInstanceOf(ExecutorService.class);
            ExecutorService wrapped = (ExecutorService) processed;
            assertThat(wrapped).isNotSameAs(raw); // 已被包装

            MDC.put(TraceContext.TRACE_ID, "trace-from-caller");
            AtomicReference<String> seen = new AtomicReference<>();
            Future<?> f = wrapped.submit(() -> seen.set(MDC.get(TraceContext.TRACE_ID)));
            f.get(5, TimeUnit.SECONDS);

            assertThat(seen.get()).isEqualTo("trace-from-caller");
        } finally {
            raw.shutdownNow();
        }
    }

    @Test
    void springThreadPoolTaskExecutorGetsDecoratorAndPropagates() throws Exception {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(1);
        // before-init 阶段挂装饰器,必须早于 initialize()(建池时才读 decorator)
        bpp.postProcessBeforeInitialization(executor, "springExecutor");
        executor.initialize();
        try {
            // after-init 对 Spring 执行器原样返回(不重复包装)
            assertThat(bpp.postProcessAfterInitialization(executor, "springExecutor")).isSameAs(executor);

            MDC.put(TraceContext.TRACE_ID, "trace-spring");
            AtomicReference<String> seen = new AtomicReference<>();
            executor.submit(() -> seen.set(MDC.get(TraceContext.TRACE_ID))).get(5, TimeUnit.SECONDS);

            assertThat(seen.get()).isEqualTo("trace-spring");
        } finally {
            executor.shutdown();
        }
    }

    @Test
    void preservesTaskExecutorTypeWhenWrappingLambdaExecutor() {
        TaskExecutor raw = Runnable::run;

        Object processed = bpp.postProcessAfterInitialization(raw, "taskExecutor");

        assertThat(processed).isInstanceOf(TaskExecutor.class);
        assertThat(processed).isNotSameAs(raw);
    }

    @Test
    void leavesExecutorApplicationListenerUntouched() {
        ExecutorApplicationListener raw = new ExecutorApplicationListener();

        Object processed = bpp.postProcessAfterInitialization(raw, "taskScheduler");

        assertThat(processed).isSameAs(raw);
    }

    @Test
    void leavesNonExecutorBeansUntouched() {
        Object bean = "not-an-executor";
        assertThat(bpp.postProcessAfterInitialization(bean, "x")).isSameAs(bean);
        assertThat(bpp.postProcessBeforeInitialization(bean, "x")).isSameAs(bean);
    }

    private static final class ExecutorApplicationListener implements TaskExecutor, ApplicationListener<ContextClosedEvent> {
        @Override
        public void execute(Runnable task) {
            task.run();
        }

        @Override
        public void onApplicationEvent(ContextClosedEvent event) {
            // no-op
        }
    }
}
