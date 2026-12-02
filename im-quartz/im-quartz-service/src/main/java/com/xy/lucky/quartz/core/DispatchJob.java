package com.xy.lucky.quartz.core;

import com.xy.lucky.logging.trace.TraceContext;
import com.xy.lucky.quartz.alarm.AlarmNotifier;
import com.xy.lucky.quartz.core.RemoteJobExecutor.JobCallContext;
import com.xy.lucky.quartz.domain.TaskInfoEntity;
import com.xy.lucky.quartz.domain.TaskLogEntity;
import com.xy.lucky.quartz.repository.TaskInfoRepository;
import com.xy.lucky.quartz.repository.TaskLogRepository;
import com.xy.lucky.rpc.api.quartz.enums.ConcurrencyStrategy;
import com.xy.lucky.rpc.api.quartz.enums.RouteStrategy;
import com.xy.lucky.rpc.api.quartz.enums.ScheduleType;
import com.xy.lucky.rpc.api.quartz.enums.TaskStatus;
import com.xy.lucky.rpc.api.quartz.enums.TriggerSource;
import com.xy.lucky.rpc.api.quartz.enums.TriggerType;
import lombok.extern.slf4j.Slf4j;
import org.quartz.Job;
import org.quartz.JobDataMap;
import org.quartz.JobDetail;
import org.quartz.JobExecutionContext;
import org.quartz.JobKey;
import org.quartz.Scheduler;
import org.quartz.SimpleScheduleBuilder;
import org.quartz.Trigger;
import org.quartz.TriggerBuilder;
import org.springframework.beans.factory.NoSuchBeanDefinitionException;
import org.springframework.context.ApplicationContext;
import org.springframework.util.StringUtils;

import java.lang.management.ManagementFactory;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * 任务分发 Job(调度核心;并行版,串行版见 {@link SerialDispatchJob})。
 *
 * <p>一次触发的完整生命周期:载入任务定义 → 阻塞策略裁决 → 执行(LOCAL Bean / REMOTE Dubbo 泛化;
 * 分片广播时向全部执行器实例扇出)→ 写执行日志(执行前先落「进行中」行以获得 logId 下发执行器,
 * 结束后回写结果)→ 失败按任务定义重试(one-shot 触发器延后补跑,重试轮次经 JobDataMap 传递,
 * 每次重试独立成一行日志,对标 xxl-job)→ 成功后触发子任务 → FIXED_DELAY 在执行完成后自排下一次。
 *
 * <p>任务定义每次触发时从库<b>现读</b>:管理端改参数/禁用后,下一次触发即生效,无需重注册。
 * 状态非 RUNNING 时跳过执行(暂停/停止竞态窗口内的触发不落业务副作用)。
 *
 * <p><b>阻塞处理策略</b>(对标 xxl-job):SERIAL 集群级串行(@DisallowConcurrentExecution);PARALLEL 直跑;
 * DISCARD_LATER 若集群内有更早的在途执行则丢弃本次(记跳过日志,不重试);COVER_EARLY 中断本节点上一轮再跑
 * (上一轮在其它节点时无法中断,记日志后并行)。
 *
 * <p><b>分片广播</b>:REMOTE + SHARDING_BROADCAST 时,取该 appName 全部在线实例,每实例一分片并行执行,
 * 每分片独立一行日志(shardIndex/shardTotal);任一分片失败视为本轮失败(重试重新广播全部分片——
 * 执行器实例可能已变化,分片映射不可复用,处理器须按分片幂等)。
 */
@Slf4j
public class DispatchJob implements Job {

    /** JobDataMap 键:任务 ID(调度身份的唯一携带物,其余全部现读)。 */
    public static final String KEY_TASK_ID = "taskId";
    /** JobDataMap 键:当前重试轮次(仅重试触发器携带;首次触发无此键=0)。 */
    public static final String KEY_RETRY_ROUND = "retryRound";
    /**
     * JobDataMap 键:调度代际(每次 {@link TaskScheduleManager#schedule} 发一个 UUID,JobDetail 与主/续排
     * 触发器同带)。FIXED_DELAY 续排只认「触发器代际 == 库中 JobDetail 代际」,上一代在途执行结束后
     * 不再往重建后的 JobDetail 上挂链,防止一条任务并行跑出两条续排链。
     */
    public static final String KEY_GENERATION = "generation";
    /** JobDataMap 键:本次触发覆盖的任务参数(手动「执行一次」带参;仅本次生效,不改定义)。 */
    public static final String KEY_PARAMS = "params";
    /** JobDataMap 键:触发来源 code(手动/父任务触发器显式携带;调度/重试由触发器组推断)。 */
    public static final String KEY_TRIGGER_SOURCE = "triggerSource";
    /** JobDataMap 键:父任务日志 ID(由父任务成功触发时携带)。 */
    public static final String KEY_PARENT_LOG_ID = "parentLogId";

    /** FIXED_DELAY 续排触发器组。 */
    public static final String FIXED_DELAY_GROUP = "FIXED_DELAY";
    public static final String RETRY_GROUP = "RETRY";
    public static final String MANUAL_GROUP = "MANUAL";
    public static final String CHILD_GROUP = "CHILD";
    /** 允许发起 FIXED_DELAY 续排的触发器组:主触发器(第一枪)与续排触发器本身;手动/重试/DEFAULT 组不续排。 */
    static final Set<String> FIXED_DELAY_CHAIN_GROUPS = Set.of(TaskScheduleManager.TRIGGER_GROUP, FIXED_DELAY_GROUP);
    /** 实际触发比计划晚于此阈值即视为过期补跑(与 Quartz misfireThreshold 同量级)。 */
    static final long MISFIRE_MARK_MILLIS = 60_000L;

    private static final String NODE = ManagementFactory.getRuntimeMXBean().getName();

    /**
     * 本进程内在途执行体:taskId → 执行体真实完成信号(不受 {@code future.cancel} 影响——cancel 后 Future 立即
     * isDone,而线程可能仍在跑)。SERIAL 用它识别「上一轮超时后仍在执行」(@DisallowConcurrentExecution 只保护
     * Quartz 工作线程,超时分支已把执行体卸到独立线程);COVER_EARLY 用它中断本节点上一轮。
     * REMOTE 任务只能中断本地等待,执行器侧无法中断,标记随本地等待退出而清除。
     */
    static final ConcurrentMap<Long, Future<?>> LOCAL_IN_FLIGHT = new ConcurrentHashMap<>();

    @Override
    public void execute(JobExecutionContext context) {
        // 每次触发现起一条链路 traceId(Quartz 复用工作线程,begin 先清残留再起链)。REMOTE 任务经 Dubbo
        // 消费端 TraceContextFilter 自动把该 traceId 带到执行器,调度→执行器日志得以串联;有超时的任务
        // 卸载到 jobExecutionExecutor(已被 BPP 包成 MDC 传播代理),同样继承本 traceId。
        TraceContext.begin();
        try {
            executeTraced(context);
        } finally {
            TraceContext.clear();
        }
    }

    private void executeTraced(JobExecutionContext context) {
        ApplicationContext spring = applicationContext(context);
        TaskInfoRepository taskRepository = spring.getBean(TaskInfoRepository.class);
        TaskLogRepository logRepository = spring.getBean(TaskLogRepository.class);

        JobDataMap data = context.getMergedJobDataMap();
        long taskId = data.getLong(KEY_TASK_ID);
        int retryRound = data.containsKey(KEY_RETRY_ROUND) ? data.getInt(KEY_RETRY_ROUND) : 0;
        String overrideParams = data.containsKey(KEY_PARAMS) ? data.getString(KEY_PARAMS) : null;
        Long parentLogId = data.containsKey(KEY_PARENT_LOG_ID) ? data.getLong(KEY_PARENT_LOG_ID) : null;

        TaskInfoEntity task = taskRepository.findById(taskId).orElse(null);
        if (task == null) {
            log.warn("任务已不存在,跳过执行: taskId={}", taskId);
            return;
        }
        if (task.getStatus() != TaskStatus.RUNNING) {
            log.debug("任务非运行态,跳过执行: taskId={}, status={}", taskId, task.getStatus());
            return;
        }
        TriggerSource source = resolveSource(context, data, retryRound);
        String params = overrideParams != null ? overrideParams : task.getJobData();

        // ---- 阻塞处理策略裁决(SERIAL 的排队由 @DisallowConcurrentExecution 保证,这里只管超时残留/丢弃/覆盖) ----
        String blockNote = null;
        String skipReason = null;
        switch (task.getConcurrencyStrategy()) {
            case SERIAL -> {
                if (isSerialStillRunning(task)) {
                    skipReason = "上一轮超时后仍在执行,本次跳过";
                }
            }
            case DISCARD_LATER -> {
                String ahead = spring.getBean(ClusterExecutionGuard.class).inFlightAhead(context);
                if (ahead != null) {
                    skipReason = "上一轮仍在执行(节点 " + ahead + "),按「丢弃后续」策略跳过";
                } else if (isRunningLocally(task.getId())) {
                    skipReason = "上一轮超时后仍在本节点执行,按「丢弃后续」策略跳过";
                }
            }
            case COVER_EARLY -> {
                boolean interrupted = interruptLocal(task.getId());
                String ahead = spring.getBean(ClusterExecutionGuard.class).inFlightAhead(context);
                if (interrupted) {
                    blockNote = "已中断本节点上一轮执行";
                }
                if (ahead != null) {
                    blockNote = (blockNote == null ? "" : blockNote + ";") + "上一轮在节点 " + ahead + " 执行中,无法跨节点中断,本轮并行";
                }
            }
            default -> {
            }
        }
        if (skipReason != null) {
            log.warn("任务触发被阻塞策略跳过: task={}/{}, strategy={}, reason={}",
                    task.getJobGroup(), task.getJobName(), task.getConcurrencyStrategy(), skipReason);
            TaskLogEntity skipRow = newLogRow(task, retryRound, source, parentLogId, null, null);
            skipRow.setSuccess(false);
            skipRow.setResultMsg(skipReason);
            skipRow.setEndTime(LocalDateTime.now());
            skipRow.setExecutionTime(0L);
            saveQuietly(logRepository, skipRow);
            return;
        }
        if (blockNote != null) {
            log.warn("任务覆盖之前: task={}/{}, note={}", task.getJobGroup(), task.getJobName(), blockNote);
        }

        // ---- 执行 ----
        boolean broadcast = task.getTriggerType() == TriggerType.REMOTE
                && task.getRouteStrategy() == RouteStrategy.SHARDING_BROADCAST;
        Exception failure = null;
        Long primaryLogId = null;
        try {
            primaryLogId = broadcast
                    ? executeBroadcast(spring, logRepository, task, params, retryRound, source, parentLogId, blockNote)
                    : executeSingle(spring, logRepository, task, params, retryRound, source, parentLogId, blockNote);
        } catch (Exception e) {
            failure = e;
            scheduleRetryIfNeeded(context, spring, task, retryRound, e);
        } finally {
            scheduleNextFixedDelayIfNeeded(context, task, retryRound);
        }
        if (failure == null) {
            triggerChildren(context, taskRepository, task, primaryLogId);
        }
    }

    // ==================== 单点执行 ====================

    /** 单点执行:先落「进行中」日志行拿到 logId(下发执行器),执行后回写;失败向上抛(已回写失败行)。 */
    private Long executeSingle(ApplicationContext spring, TaskLogRepository logRepository, TaskInfoEntity task,
                               String params, int retryRound, TriggerSource source, Long parentLogId,
                               String blockNote) throws Exception {
        TaskLogEntity row = newLogRow(task, retryRound, source, parentLogId, null, null);
        row = saveQuietly(logRepository, row);
        long logId = row.getId() == null ? 0L : row.getId();
        long startNanos = System.nanoTime();
        try {
            String result = executeWithTimeout(spring, task, () -> doExecute(spring, task, params,
                    JobCallContext.single(task.getId(), logId)));
            row.setSuccess(true);
            row.setResultMsg(truncate(prefix(blockNote, result), 1000));
            return row.getId();
        } catch (Exception e) {
            row.setSuccess(false);
            row.setResultMsg(truncate(blockNote, 1000));
            row.setExceptionInfo(truncate(stackTraceOf(e), 8000));
            throw e;
        } finally {
            row.setEndTime(LocalDateTime.now());
            row.setExecutionTime((System.nanoTime() - startNanos) / 1_000_000);
            saveQuietly(logRepository, row);
        }
    }

    // ==================== 分片广播 ====================

    /**
     * 分片广播:列出该 appName 全部在线执行器实例 → 每实例一分片(shardIndex=下标,shardTotal=实例数),
     * 各分片并行执行、各自一行日志;任一分片失败则聚合抛出(重试重新广播全部分片)。
     * 无在线实例视为失败(而非静默成功):这与「本轮该干的活没人干」的事实一致。
     */
    private Long executeBroadcast(ApplicationContext spring, TaskLogRepository logRepository, TaskInfoEntity task,
                                  String params, int retryRound, TriggerSource source, Long parentLogId,
                                  String blockNote) throws Exception {
        RemoteJobExecutor executor = spring.getBean(RemoteJobExecutor.class);
        List<String> addresses = executor.listProviderAddresses(task.getAppName());
        executor.evictStaleDirectReferences(task.getAppName(), addresses);
        if (addresses.isEmpty()) {
            TaskLogEntity row = newLogRow(task, retryRound, source, parentLogId, null, 0);
            row.setSuccess(false);
            row.setResultMsg("分片广播:执行器 " + task.getAppName() + " 无在线实例");
            row.setEndTime(LocalDateTime.now());
            row.setExecutionTime(0L);
            saveQuietly(logRepository, row);
            throw new IllegalStateException("分片广播失败:执行器 " + task.getAppName() + " 无在线实例");
        }
        int total = addresses.size();
        ExecutorService pool = spring.getBean("jobExecutionExecutor", ExecutorService.class);
        List<TaskLogEntity> rows = new ArrayList<>(total);
        List<Future<String>> futures = new ArrayList<>(total);
        for (int i = 0; i < total; i++) {
            TaskLogEntity row = newLogRow(task, retryRound, source, parentLogId, i, total);
            row.setExecutionNode(NODE + " → " + addresses.get(i));
            row = saveQuietly(logRepository, row);
            rows.add(row);
            final int index = i;
            final String address = addresses.get(i);
            final long logId = row.getId() == null ? 0L : row.getId();
            futures.add(pool.submit(() -> executeWithTimeout(spring, task, () -> executor.executeAt(
                    task.getAppName(), address, task.getJobHandler(), params, timeoutOf(task),
                    new JobCallContext(task.getId(), logId, index, total)))));
        }
        int failed = 0;
        Exception first = null;
        long startNanos = System.nanoTime();
        for (int i = 0; i < total; i++) {
            TaskLogEntity row = rows.get(i);
            try {
                String result = futures.get(i).get();
                row.setSuccess(true);
                row.setResultMsg(truncate(prefix(blockNote, result), 1000));
            } catch (ExecutionException ee) {
                Throwable cause = ee.getCause() == null ? ee : ee.getCause();
                failed++;
                first = first == null ? (cause instanceof Exception ex ? ex : new RuntimeException(cause)) : first;
                row.setSuccess(false);
                row.setExceptionInfo(truncate(stackTraceOf(cause), 8000));
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
                failed++;
                first = first == null ? ie : first;
                row.setSuccess(false);
                row.setExceptionInfo("interrupted");
            } finally {
                row.setEndTime(LocalDateTime.now());
                row.setExecutionTime((System.nanoTime() - startNanos) / 1_000_000);
                saveQuietly(logRepository, row);
            }
        }
        if (failed > 0) {
            throw new IllegalStateException("分片广播 " + failed + "/" + total + " 个分片失败: "
                    + (first == null ? "" : first.getMessage()), first);
        }
        log.info("分片广播完成: task={}/{}, shards={}", task.getJobGroup(), task.getJobName(), total);
        return rows.get(0).getId();
    }

    // ==================== 阻塞策略辅助(本进程) ====================

    /** SERIAL 任务:上一轮超时后的执行体是否仍在本进程内运行。 */
    static boolean isSerialStillRunning(TaskInfoEntity task) {
        if (task.getConcurrencyStrategy() != ConcurrencyStrategy.SERIAL) {
            return false;
        }
        return isRunningLocally(task.getId());
    }

    static boolean isRunningLocally(long taskId) {
        Future<?> previous = LOCAL_IN_FLIGHT.get(taskId);
        return previous != null && !previous.isDone();
    }

    /** COVER_EARLY:中断本节点该任务在途执行体;返回是否确有在途被中断。 */
    static boolean interruptLocal(long taskId) {
        Future<?> previous = LOCAL_IN_FLIGHT.get(taskId);
        if (previous == null || previous.isDone()) {
            return false;
        }
        previous.cancel(true);
        return true;
    }

    /**
     * 有界执行:任务配了 timeout(>0)时,把执行体放到独立线程上跑,由本线程 {@code future.get(timeout)}
     * 兜住时限。统一覆盖 LOCAL(无原生超时)与 REMOTE(除 Dubbo 调用超时外再加一层总时限),超时即
     * 中断执行线程并抛 {@link JobTimeoutException}——让「超时」成为可识别的独立失败结果。timeout=0 时零开销直跑;
     * 例外:COVER_EARLY 任务即使无超时也卸到独立线程(不限时等待),否则下一轮无从中断上一轮。
     */
    static String executeWithTimeout(ApplicationContext spring, TaskInfoEntity task, Callable<String> body) throws Exception {
        int timeoutSec = timeoutOf(task);
        boolean offload = timeoutSec > 0 || task.getConcurrencyStrategy() == ConcurrencyStrategy.COVER_EARLY;
        if (!offload) {
            return body.call();
        }
        ExecutorService pool = spring.getBean("jobExecutionExecutor", ExecutorService.class);
        CompletableFuture<Void> completion = new CompletableFuture<>();
        InFlightHandle handle = new InFlightHandle(completion);
        LOCAL_IN_FLIGHT.put(task.getId(), handle);
        Future<String> future;
        try {
            future = pool.submit(() -> {
                try {
                    return body.call();
                } finally {
                    completion.complete(null);
                    LOCAL_IN_FLIGHT.remove(task.getId(), handle);
                }
            });
            handle.bind(future);
        } catch (RuntimeException rejected) {
            // 执行池饱和被拒:执行体从未开始,标记即刻清除;异常按普通失败走重试链
            completion.complete(null);
            LOCAL_IN_FLIGHT.remove(task.getId(), handle);
            throw rejected;
        }
        try {
            return timeoutSec > 0 ? future.get(timeoutSec, TimeUnit.SECONDS) : future.get();
        } catch (TimeoutException te) {
            future.cancel(true); // 尽力中断:LOCAL 需响应中断;REMOTE 中断会打断 Dubbo 响应等待
            throw new JobTimeoutException(timeoutSec);
        } catch (ExecutionException ee) {
            Throwable cause = ee.getCause();
            if (cause instanceof Exception ex) {
                throw ex; // 还原执行体真实异常,保持原有失败/重试语义
            }
            throw new RuntimeException(cause);
        } catch (InterruptedException ie) {
            future.cancel(true);
            Thread.currentThread().interrupt();
            throw ie;
        }
    }

    /**
     * 在途句柄:isDone 看执行体<b>真实完成</b>信号(而非被 cancel 的 Future),cancel 则转发到执行线程的 Future
     * (COVER_EARLY 中断用)。
     */
    static final class InFlightHandle extends CompletableFuture<Void> {
        private final CompletableFuture<Void> completion;
        private volatile Future<?> worker;

        InFlightHandle(CompletableFuture<Void> completion) {
            this.completion = completion;
        }

        void bind(Future<?> worker) {
            this.worker = worker;
        }

        @Override
        public boolean isDone() {
            return completion.isDone();
        }

        @Override
        public boolean cancel(boolean mayInterruptIfRunning) {
            Future<?> w = worker;
            return w != null && w.cancel(mayInterruptIfRunning);
        }
    }

    private static String doExecute(ApplicationContext spring, TaskInfoEntity task, String params, JobCallContext callContext)
            throws Exception {
        if (task.getTriggerType() == TriggerType.REMOTE) {
            return spring.getBean(RemoteJobExecutor.class).execute(
                    task.getAppName(), task.getJobHandler(), params, timeoutOf(task), task.getRouteStrategy(), callContext);
        }
        return resolveLocalJob(spring, task.getJobClass()).execute(params);
    }

    /** LOCAL:jobClass 先按 Bean 名解析,再按类全名从容器取(两者都要求实现 {@link LocalJob})。 */
    static LocalJob resolveLocalJob(ApplicationContext spring, String jobClass) throws Exception {
        if (jobClass == null || jobClass.isBlank()) {
            throw new IllegalArgumentException("LOCAL 任务的 jobClass 不能为空");
        }
        try {
            Object bean = spring.getBean(jobClass);
            if (bean instanceof LocalJob localJob) {
                return localJob;
            }
            throw new IllegalArgumentException("Bean " + jobClass + " 未实现 LocalJob");
        } catch (NoSuchBeanDefinitionException ignored) {
            Class<?> clazz = Class.forName(jobClass);
            Object bean = spring.getBean(clazz);
            if (bean instanceof LocalJob localJob) {
                return localJob;
            }
            throw new IllegalArgumentException(jobClass + " 未实现 LocalJob");
        }
    }

    // ==================== 触发来源 / 子任务 ====================

    /**
     * 触发来源:触发器显式携带优先(手动/父任务);否则按触发器组推断(RETRY 组=重试);再看实际触发时刻
     * 比计划晚于阈值=过期补跑;其余为常规调度。
     */
    static TriggerSource resolveSource(JobExecutionContext context, JobDataMap data, int retryRound) {
        if (data.containsKey(KEY_TRIGGER_SOURCE)) {
            TriggerSource explicit = TriggerSource.of(data.getInt(KEY_TRIGGER_SOURCE));
            if (explicit != null) {
                return explicit;
            }
        }
        if (retryRound > 0) {
            return TriggerSource.RETRY;
        }
        Trigger fired = context.getTrigger();
        String group = fired == null ? null : fired.getKey().getGroup();
        if (RETRY_GROUP.equals(group)) {
            return TriggerSource.RETRY;
        }
        if (MANUAL_GROUP.equals(group)) {
            return TriggerSource.MANUAL;
        }
        if (CHILD_GROUP.equals(group)) {
            return TriggerSource.PARENT;
        }
        Date scheduled = context.getScheduledFireTime();
        Date actual = context.getFireTime();
        if (scheduled != null && actual != null && actual.getTime() - scheduled.getTime() > MISFIRE_MARK_MILLIS) {
            return TriggerSource.MISFIRE;
        }
        return TriggerSource.SCHEDULE;
    }

    /**
     * 成功后触发子任务(对标 xxl-job 子任务依赖):子任务须存在且 RUNNING、已在调度器注册,以 one-shot 触发器
     * 立即触发,携带父日志 ID 与 PARENT 来源;任一子任务触发失败只记日志,不影响本任务结果与其余子任务。
     */
    void triggerChildren(JobExecutionContext context, TaskInfoRepository taskRepository, TaskInfoEntity task, Long parentLogId) {
        List<Long> childIds = parseChildIds(task.getChildTaskIds());
        if (childIds.isEmpty()) {
            return;
        }
        Scheduler scheduler;
        try {
            scheduler = context.getScheduler();
        } catch (Exception e) {
            log.warn("触发子任务失败(取不到调度器): task={}/{}", task.getJobGroup(), task.getJobName(), e);
            return;
        }
        for (Long childId : childIds) {
            if (childId.equals(task.getId())) {
                log.warn("子任务指向自身,忽略: task={}/{}", task.getJobGroup(), task.getJobName());
                continue;
            }
            TaskInfoEntity child = taskRepository.findById(childId).orElse(null);
            if (child == null) {
                log.warn("子任务不存在,忽略: parent={}/{}, childId={}", task.getJobGroup(), task.getJobName(), childId);
                continue;
            }
            if (child.getStatus() != TaskStatus.RUNNING) {
                log.info("子任务非运行态,不触发: parent={}/{}, child={}/{}, status={}",
                        task.getJobGroup(), task.getJobName(), child.getJobGroup(), child.getJobName(), child.getStatus());
                continue;
            }
            try {
                JobKey childKey = TaskScheduleManager.jobKeyOf(child);
                if (!scheduler.checkExists(childKey)) {
                    log.warn("子任务未注册调度,不触发: child={}/{}", child.getJobGroup(), child.getJobName());
                    continue;
                }
                JobDataMap data = new JobDataMap();
                data.put(KEY_TASK_ID, child.getId());
                data.put(KEY_TRIGGER_SOURCE, TriggerSource.PARENT.getCode());
                if (parentLogId != null) {
                    data.put(KEY_PARENT_LOG_ID, parentLogId);
                }
                scheduler.scheduleJob(TriggerBuilder.newTrigger()
                        .withIdentity("child-" + child.getId() + "-" + UUID.randomUUID(), CHILD_GROUP)
                        .forJob(childKey)
                        .usingJobData(data)
                        .startNow()
                        .withSchedule(SimpleScheduleBuilder.simpleSchedule().withMisfireHandlingInstructionFireNow())
                        .build());
                log.info("已触发子任务: parent={}/{} → child={}/{}",
                        task.getJobGroup(), task.getJobName(), child.getJobGroup(), child.getJobName());
            } catch (Exception e) {
                log.warn("触发子任务失败: parent={}/{}, childId={}", task.getJobGroup(), task.getJobName(), childId, e);
            }
        }
    }

    /** 逗号串 → 去重有序的 ID 列表(非法片段忽略)。 */
    static List<Long> parseChildIds(String childTaskIds) {
        List<Long> ids = new ArrayList<>();
        if (!StringUtils.hasText(childTaskIds)) {
            return ids;
        }
        for (String part : childTaskIds.split(",")) {
            String s = part.trim();
            if (s.isEmpty()) {
                continue;
            }
            try {
                long id = Long.parseLong(s);
                if (!ids.contains(id)) {
                    ids.add(id);
                }
            } catch (NumberFormatException ignored) {
                // 非法片段忽略(定义校验已在入口拦,这里只防御存量脏数据)
            }
        }
        return ids;
    }

    // ==================== 重试 / 续排 / 告警 ====================

    /** 失败重试:按任务定义补挂 one-shot 触发器;重试耗尽记 ERROR 并外呼告警(失败/超时区分)。 */
    private void scheduleRetryIfNeeded(JobExecutionContext context, ApplicationContext spring,
                                       TaskInfoEntity task, int retryRound, Exception cause) {
        int maxRetry = task.getRetryCount() == null ? 0 : task.getRetryCount();
        if (retryRound >= maxRetry) {
            boolean timeout = isTimeout(cause);
            log.error("任务最终失败(重试耗尽): task={}/{}, rounds={}, timeout={}, alarmEmail={}, cause={}",
                    task.getJobGroup(), task.getJobName(), retryRound, timeout, task.getAlarmEmail(), cause.getMessage());
            fireAlarm(spring, task, retryRound, cause, timeout);
            return;
        }
        int delaySec = Math.max(1, task.getRetryInterval() == null ? 10 : task.getRetryInterval());
        try {
            Scheduler scheduler = context.getScheduler();
            JobDataMap data = new JobDataMap();
            data.put(KEY_TASK_ID, task.getId());
            data.put(KEY_RETRY_ROUND, retryRound + 1);
            // 带参手动触发的重试沿用同一份覆盖参数
            JobDataMap fired = context.getMergedJobDataMap();
            if (fired.containsKey(KEY_PARAMS)) {
                data.put(KEY_PARAMS, fired.getString(KEY_PARAMS));
            }
            scheduler.scheduleJob(TriggerBuilder.newTrigger()
                    .withIdentity("retry-" + task.getId() + "-" + UUID.randomUUID(), RETRY_GROUP)
                    .forJob(context.getJobDetail().getKey())
                    .usingJobData(data)
                    .startAt(Date.from(java.time.Instant.now().plus(Duration.ofSeconds(delaySec))))
                    .withSchedule(SimpleScheduleBuilder.simpleSchedule().withMisfireHandlingInstructionFireNow())
                    .build());
            log.warn("任务执行失败,已安排第 {} 次重试({}s 后): task={}/{}",
                    retryRound + 1, delaySec, task.getJobGroup(), task.getJobName());
        } catch (Exception e) {
            log.error("安排任务重试失败: task={}/{}", task.getJobGroup(), task.getJobName(), e);
        }
    }

    /**
     * FIXED_DELAY:本轮(含重试轮)结束后续排下一次;重试轮不续排,由首轮触发链负责。
     *
     * <p>代际守卫:只有主触发器/续排触发器组、且触发器代际与<b>库中现存</b> JobDetail 代际一致时才续排
     * (context 里的 JobDetail 是触发时的快照,重建调度后它仍是旧代际,须现读)。手动/重试/DEFAULT 组的
     * 触发不开新链;代际不一致说明调度已重建、新链已由新主触发器开启,旧链到此为止。
     */
    void scheduleNextFixedDelayIfNeeded(JobExecutionContext context, TaskInfoEntity task, int retryRound) {
        if (task.getScheduleType() != ScheduleType.FIXED_DELAY || retryRound > 0) {
            return;
        }
        Long interval = task.getRepeatInterval();
        if (interval == null || interval <= 0) {
            return;
        }
        Trigger fired = context.getTrigger();
        if (fired == null || !FIXED_DELAY_CHAIN_GROUPS.contains(fired.getKey().getGroup())) {
            log.debug("FIXED_DELAY 非链上触发器,不续排: task={}/{}, trigger={}",
                    task.getJobGroup(), task.getJobName(), fired == null ? null : fired.getKey());
            return;
        }
        try {
            Scheduler scheduler = context.getScheduler();
            String generation = fired.getJobDataMap().getString(KEY_GENERATION);
            JobDetail current = scheduler.getJobDetail(context.getJobDetail().getKey());
            String currentGeneration = current == null ? null : current.getJobDataMap().getString(KEY_GENERATION);
            if (generation == null || !Objects.equals(generation, currentGeneration)) {
                log.info("FIXED_DELAY 代际不一致(调度已重建/摘除),旧链终止: task={}/{}, trigger={}, current={}",
                        task.getJobGroup(), task.getJobName(), generation, currentGeneration);
                return;
            }
            JobDataMap data = new JobDataMap();
            data.put(KEY_TASK_ID, task.getId());
            data.put(KEY_GENERATION, generation);
            scheduler.scheduleJob(TriggerBuilder.newTrigger()
                    .withIdentity("delay-" + task.getId() + "-" + UUID.randomUUID(), FIXED_DELAY_GROUP)
                    .forJob(context.getJobDetail().getKey())
                    .usingJobData(data)
                    .startAt(Date.from(java.time.Instant.now().plusMillis(interval)))
                    .withSchedule(SimpleScheduleBuilder.simpleSchedule().withMisfireHandlingInstructionFireNow())
                    .build());
        } catch (Exception e) {
            log.error("FIXED_DELAY 续排失败,任务链中断: task={}/{}", task.getJobGroup(), task.getJobName(), e);
        }
    }

    /** 重试耗尽后外呼告警(旁路,失败不影响任务):超时走超时告警,其余走失败告警。 */
    private void fireAlarm(ApplicationContext spring, TaskInfoEntity task, int retryRound, Throwable cause, boolean timeout) {
        try {
            AlarmNotifier notifier = spring.getBean(AlarmNotifier.class);
            if (timeout) {
                long timeoutSec = task.getTimeout() == null ? 0 : task.getTimeout();
                notifier.notifyTaskTimeout(task, retryRound, timeoutSec);
            } else {
                notifier.notifyTaskFailure(task, retryRound, cause);
            }
        } catch (Exception e) {
            log.warn("触发任务告警失败(不影响任务): task={}/{}", task.getJobGroup(), task.getJobName(), e);
        }
    }

    /** 是否超时失败:识别本地包装的 {@link JobTimeoutException} 与 Dubbo 层超时(类名含 Timeout),据此区分告警类型。 */
    private static boolean isTimeout(Throwable t) {
        for (Throwable c = t; c != null; c = c.getCause()) {
            if (c.getClass().getSimpleName().contains("Timeout")) {
                return true;
            }
        }
        return false;
    }

    // ==================== helpers ====================

    private static TaskLogEntity newLogRow(TaskInfoEntity task, int retryRound, TriggerSource source, Long parentLogId,
                                           Integer shardIndex, Integer shardTotal) {
        TaskLogEntity row = new TaskLogEntity();
        row.setTaskId(task.getId());
        row.setJobName(task.getJobName());
        row.setJobGroup(task.getJobGroup());
        row.setStartTime(LocalDateTime.now());
        row.setRetryCount(retryRound);
        row.setExecutionNode(NODE);
        row.setTriggerSource(source == null ? TriggerSource.SCHEDULE : source);
        row.setParentLogId(parentLogId);
        row.setShardIndex(shardIndex);
        row.setShardTotal(shardTotal);
        return row;
    }

    private static int timeoutOf(TaskInfoEntity task) {
        return task.getTimeout() == null ? 0 : task.getTimeout();
    }

    private static String prefix(String note, String result) {
        if (note == null) {
            return result;
        }
        return result == null ? "[" + note + "]" : "[" + note + "] " + result;
    }

    private static ApplicationContext applicationContext(JobExecutionContext context) {
        try {
            return (ApplicationContext) context.getScheduler().getContext().get("applicationContext");
        } catch (Exception e) {
            throw new IllegalStateException("SchedulerContext 缺少 applicationContext(见 QuartzSchedulerConfig)", e);
        }
    }

    /** 落库失败只记日志(日志是旁路,不能拖垮执行);返回持久化后的实体(拿 id)。 */
    private static TaskLogEntity saveQuietly(TaskLogRepository repository, TaskLogEntity row) {
        try {
            TaskLogEntity saved = repository.save(row);
            return saved == null ? row : saved;
        } catch (Exception e) {
            log.error("执行日志落库失败: task={}/{}", row.getJobGroup(), row.getJobName(), e);
            return row;
        }
    }

    private static String stackTraceOf(Throwable e) {
        java.io.StringWriter writer = new java.io.StringWriter();
        e.printStackTrace(new java.io.PrintWriter(writer));
        return writer.toString();
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
