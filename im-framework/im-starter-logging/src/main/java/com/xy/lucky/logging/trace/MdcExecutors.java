package com.xy.lucky.logging.trace;

import org.springframework.core.task.TaskExecutor;

import java.util.Collection;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;

/**
 * 把原生 JDK 执行器包成「MDC 传播代理」。
 *
 * <p>本仓大量用原生 {@code Executors.newThreadPerTaskExecutor}/{@code ThreadPoolExecutor}(而非 Spring
 * 的 TaskExecutor,后者由 {@link MdcTaskDecorator} 覆盖),它们无法挂 TaskDecorator。此处用委派代理:
 * 每个提交的任务经 {@link TraceContext#wrap} 传播链路,其余方法透传给原执行器。由
 * {@link MdcExecutorBeanPostProcessor} 对执行器 Bean 自动套用,业务零改。
 */
public final class MdcExecutors {

    private MdcExecutors() {
    }

    /** 按具体类型选择合适的代理;已是本代理或 Spring 执行器则原样返回(避免双重装饰)。 */
    public static Executor wrap(Executor executor) {
        if (executor == null
                || executor instanceof MdcExecutorService
                || executor instanceof MdcTaskExecutorAdapter
                || executor instanceof MdcExecutorAdapter) {
            return executor;
        }
        if (executor instanceof ScheduledExecutorService scheduled) {
            return new MdcScheduledExecutorService(scheduled);
        }
        if (executor instanceof ExecutorService service) {
            return new MdcExecutorService(service);
        }
        if (executor instanceof TaskExecutor taskExecutor) {
            return new MdcTaskExecutorAdapter(taskExecutor);
        }
        return new MdcExecutorAdapter(executor);
    }

    /** 保留 Spring {@link TaskExecutor} 类型的代理，避免按接口注入时 Bean 类型不匹配。 */
    static final class MdcTaskExecutorAdapter implements TaskExecutor {
        private final TaskExecutor delegate;

        MdcTaskExecutorAdapter(TaskExecutor delegate) {
            this.delegate = delegate;
        }

        @Override
        public void execute(Runnable command) {
            delegate.execute(TraceContext.wrap(command));
        }
    }

    /** 纯 {@link Executor}(只有 execute)的代理。 */
    static final class MdcExecutorAdapter implements Executor {
        private final Executor delegate;

        MdcExecutorAdapter(Executor delegate) {
            this.delegate = delegate;
        }

        @Override
        public void execute(Runnable command) {
            delegate.execute(TraceContext.wrap(command));
        }
    }

    /** {@link ExecutorService} 代理:提交类方法包装,生命周期方法透传。 */
    static class MdcExecutorService implements ExecutorService {
        protected final ExecutorService delegate;

        MdcExecutorService(ExecutorService delegate) {
            this.delegate = delegate;
        }

        @Override
        public void execute(Runnable command) {
            delegate.execute(TraceContext.wrap(command));
        }

        @Override
        public Future<?> submit(Runnable task) {
            return delegate.submit(TraceContext.wrap(task));
        }

        @Override
        public <T> Future<T> submit(Runnable task, T result) {
            return delegate.submit(TraceContext.wrap(task), result);
        }

        @Override
        public <T> Future<T> submit(Callable<T> task) {
            return delegate.submit(TraceContext.wrap(task));
        }

        @Override
        public <T> List<Future<T>> invokeAll(Collection<? extends Callable<T>> tasks) throws InterruptedException {
            return delegate.invokeAll(wrapAll(tasks));
        }

        @Override
        public <T> List<Future<T>> invokeAll(Collection<? extends Callable<T>> tasks, long timeout, TimeUnit unit)
                throws InterruptedException {
            return delegate.invokeAll(wrapAll(tasks), timeout, unit);
        }

        @Override
        public <T> T invokeAny(Collection<? extends Callable<T>> tasks)
                throws InterruptedException, ExecutionException {
            return delegate.invokeAny(wrapAll(tasks));
        }

        @Override
        public <T> T invokeAny(Collection<? extends Callable<T>> tasks, long timeout, TimeUnit unit)
                throws InterruptedException, ExecutionException, TimeoutException {
            return delegate.invokeAny(wrapAll(tasks), timeout, unit);
        }

        protected <T> Collection<? extends Callable<T>> wrapAll(Collection<? extends Callable<T>> tasks) {
            return tasks.stream().map(TraceContext::wrap).collect(Collectors.toList());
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

        @Override
        public void close() {
            delegate.close();
        }
    }

    /** {@link ScheduledExecutorService} 代理:周期任务用 {@link TraceContext#wrapEntry}(每轮独立链路)。 */
    static final class MdcScheduledExecutorService extends MdcExecutorService implements ScheduledExecutorService {
        private final ScheduledExecutorService scheduled;

        MdcScheduledExecutorService(ScheduledExecutorService scheduled) {
            super(scheduled);
            this.scheduled = scheduled;
        }

        @Override
        public ScheduledFuture<?> schedule(Runnable command, long delay, TimeUnit unit) {
            return scheduled.schedule(TraceContext.wrap(command), delay, unit);
        }

        @Override
        public <V> ScheduledFuture<V> schedule(Callable<V> callable, long delay, TimeUnit unit) {
            return scheduled.schedule(TraceContext.wrap(callable), delay, unit);
        }

        @Override
        public ScheduledFuture<?> scheduleAtFixedRate(Runnable command, long initialDelay, long period, TimeUnit unit) {
            return scheduled.scheduleAtFixedRate(TraceContext.wrapEntry(command), initialDelay, period, unit);
        }

        @Override
        public ScheduledFuture<?> scheduleWithFixedDelay(Runnable command, long initialDelay, long delay, TimeUnit unit) {
            return scheduled.scheduleWithFixedDelay(TraceContext.wrapEntry(command), initialDelay, delay, unit);
        }
    }
}
