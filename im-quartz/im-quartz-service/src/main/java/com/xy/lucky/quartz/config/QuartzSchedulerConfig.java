package com.xy.lucky.quartz.config;

import com.xy.lucky.quartz.core.TaskScheduleManager;
import com.xy.lucky.quartz.domain.TaskInfoEntity;
import com.xy.lucky.quartz.repository.TaskInfoRepository;
import com.xy.lucky.rpc.api.quartz.enums.TaskStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.quartz.Scheduler;
import org.springframework.boot.quartz.autoconfigure.SchedulerFactoryBeanCustomizer;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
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

    private final ApplicationContext applicationContext;

    @Bean
    public SchedulerFactoryBeanCustomizer schedulerContextCustomizer() {
        return factory -> factory.setApplicationContextSchedulerContextKey("applicationContext");
    }

    /**
     * 任务执行线程池:仅供「有超时(timeout>0)」的任务把执行体放到独立线程上跑,
     * 由 Quartz 工作线程 {@code future.get(timeout)} 兜住时限、超时即中断。
     *
     * <p>并发上限被 Quartz 线程数(threadCount=10)天然约束——最多同时有那么多任务在执行,
     * 故用可回收的 cached 池即可,空闲线程自动回收;守护线程,进程退出不被它阻塞。
     */
    @Bean(name = "jobExecutionExecutor", destroyMethod = "shutdownNow")
    public ExecutorService jobExecutionExecutor() {
        AtomicInteger seq = new AtomicInteger();
        return Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(r, "quartz-job-exec-" + seq.incrementAndGet());
            t.setDaemon(true);
            return t;
        });
    }

    @EventListener(ApplicationReadyEvent.class)
    public void reconcileOnReady() {
        TaskInfoRepository repository = applicationContext.getBean(TaskInfoRepository.class);
        TaskScheduleManager manager = applicationContext.getBean(TaskScheduleManager.class);
        Scheduler scheduler = applicationContext.getBean(Scheduler.class);
        try {
            List<TaskInfoEntity> running = repository.findByStatus(TaskStatus.RUNNING);
            int registered = 0;
            for (TaskInfoEntity task : running) {
                if (!scheduler.checkExists(TaskScheduleManager.jobKeyOf(task))) {
                    manager.schedule(task);
                    registered++;
                }
            }
            log.info("调度对账完成: running={}, 本次补注册={}", running.size(), registered);
        } catch (Exception e) {
            log.error("调度对账失败(不阻断启动,可经管理端手动启停收敛)", e);
        }
    }
}
