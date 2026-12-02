package com.xy.lucky.quartz.config;

import com.xy.lucky.quartz.core.TaskScheduleManager;
import com.xy.lucky.quartz.domain.TaskInfoEntity;
import com.xy.lucky.quartz.repository.TaskInfoRepository;
import com.xy.lucky.rpc.api.quartz.enums.TaskStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.quartz.ObjectAlreadyExistsException;
import org.quartz.Scheduler;
import org.springframework.boot.quartz.autoconfigure.QuartzProperties;
import org.springframework.boot.quartz.autoconfigure.SchedulerFactoryBeanCustomizer;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;

import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Quartz 装配:
 * - 把 Spring ApplicationContext 放进 SchedulerContext(DispatchJob 是 Quartz 反射建的,不归容器管,
 *   经此拿 Repository/执行器 Bean——比 JobFactory 注入更稳:重试触发器反序列化路径同样适用);
 * - 启动对账:以 task_info 为权威,把 RUNNING 任务补注册进调度器(新节点加入集群/全量冷启动均收敛,
 *   schedule 幂等,多实例并发对账最终一致)。
 */
@Slf4j
@Configuration
@RequiredArgsConstructor
public class QuartzSchedulerConfig {

    /** Quartz 工作线程数配置键(application.yml spring.quartz.properties);缺省与 Quartz 默认一致。 */
    static final String QUARTZ_THREAD_COUNT = "org.quartz.threadPool.threadCount";
    static final int DEFAULT_QUARTZ_THREADS = 10;

    private final ApplicationContext applicationContext;

    @Bean
    public SchedulerFactoryBeanCustomizer schedulerContextCustomizer() {
        return factory -> factory.setApplicationContextSchedulerContextKey("applicationContext");
    }

    /**
     * 任务执行线程池:仅供「有超时(timeout>0)」的任务把执行体放到独立线程上跑,
     * 由 Quartz 工作线程 {@code future.get(timeout)} 兜住时限、超时即中断。
     *
     * <p>有界:核心=Quartz 线程数(同时最多那么多任务在等结果),最大=2 倍(超时后未响应中断、仍在跑的
     * 执行体占着线程时给新触发留余量),队列=Quartz 线程数;饱和即拒绝(WARN + RejectedExecutionException,
     * 由 DispatchJob 按普通失败走重试),不用 CallerRuns——那会把执行体拉回 Quartz 线程同步跑、超时形同虚设。
     * 守护线程,进程退出不被它阻塞。
     */
    @Bean(name = "jobExecutionExecutor", destroyMethod = "shutdownNow")
    public ExecutorService jobExecutionExecutor(QuartzProperties quartzProperties) {
        return newJobExecutionExecutor(quartzThreads(quartzProperties));
    }

    static ThreadPoolExecutor newJobExecutionExecutor(int quartzThreads) {
        int core = Math.max(1, quartzThreads);
        AtomicInteger seq = new AtomicInteger();
        ThreadPoolExecutor pool = new ThreadPoolExecutor(core, core * 2, 60, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(core),
                r -> {
                    Thread t = new Thread(r, "quartz-job-exec-" + seq.incrementAndGet());
                    t.setDaemon(true);
                    return t;
                },
                (r, executor) -> {
                    log.warn("任务执行池饱和,本次执行被拒绝(按失败重试): active={}, queue={}, max={}",
                            executor.getActiveCount(), executor.getQueue().size(), executor.getMaximumPoolSize());
                    throw new RejectedExecutionException("jobExecutionExecutor saturated");
                });
        pool.allowCoreThreadTimeOut(true);
        return pool;
    }

    static int quartzThreads(QuartzProperties quartzProperties) {
        String value = quartzProperties == null ? null : quartzProperties.getProperties().get(QUARTZ_THREAD_COUNT);
        try {
            return value == null || value.isBlank() ? DEFAULT_QUARTZ_THREADS : Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            log.warn("Quartz 线程数配置非法,回落默认: {}={}, default={}", QUARTZ_THREAD_COUNT, value, DEFAULT_QUARTZ_THREADS);
            return DEFAULT_QUARTZ_THREADS;
        }
    }

    @EventListener(ApplicationReadyEvent.class)
    public void reconcileOnReady() {
        TaskInfoRepository repository = applicationContext.getBean(TaskInfoRepository.class);
        TaskScheduleManager manager = applicationContext.getBean(TaskScheduleManager.class);
        Scheduler scheduler = applicationContext.getBean(Scheduler.class);
        List<TaskInfoEntity> running;
        try {
            running = repository.findByStatus(TaskStatus.RUNNING);
        } catch (Exception e) {
            log.error("调度对账失败(不阻断启动,可经管理端手动启停收敛)", e);
            return;
        }
        int registered = reconcile(running, scheduler, manager);
        log.info("调度对账完成: running={}, 本次补注册={}", running.size(), registered);
    }

    /**
     * 逐条对账:单条失败不拖累其余。{@link ObjectAlreadyExistsException} 视为已收敛
     * (多实例并发对账/checkExists 与 scheduleJob 之间被别的节点抢先注册),其它异常 WARN 后继续下一条。
     */
    static int reconcile(List<TaskInfoEntity> running, Scheduler scheduler, TaskScheduleManager manager) {
        int registered = 0;
        for (TaskInfoEntity task : running) {
            try {
                if (!scheduler.checkExists(TaskScheduleManager.jobKeyOf(task))) {
                    manager.schedule(task);
                    registered++;
                }
            } catch (Exception e) {
                if (isAlreadyExists(e)) {
                    log.debug("调度对账:任务已被其它节点注册,视为已收敛: {}/{}", task.getJobGroup(), task.getJobName());
                    continue;
                }
                log.warn("调度对账:单条任务补注册失败,继续下一条: {}/{}, reason={}",
                        task.getJobGroup(), task.getJobName(), e.getMessage());
            }
        }
        return registered;
    }

    private static boolean isAlreadyExists(Throwable t) {
        for (Throwable c = t; c != null; c = c.getCause()) {
            if (c instanceof ObjectAlreadyExistsException) {
                return true;
            }
        }
        return false;
    }
}
