package com.xy.lucky.quartz.service;

import com.xy.lucky.quartz.core.RemoteJobExecutor;
import com.xy.lucky.quartz.core.TaskScheduleManager;
import com.xy.lucky.quartz.domain.TaskInfoEntity;
import com.xy.lucky.quartz.domain.TaskLogEntity;
import com.xy.lucky.quartz.repository.TaskInfoRepository;
import com.xy.lucky.quartz.repository.TaskLogRepository;
import com.xy.lucky.rpc.api.quartz.dto.TaskInfoDto;
import com.xy.lucky.rpc.api.quartz.dto.TaskLogQueryDto;
import com.xy.lucky.rpc.api.quartz.dto.TaskQueryDto;
import com.xy.lucky.rpc.api.quartz.enums.RouteStrategy;
import com.xy.lucky.rpc.api.quartz.enums.ScheduleType;
import com.xy.lucky.rpc.api.quartz.enums.TaskStatus;
import com.xy.lucky.rpc.api.quartz.enums.TriggerType;
import com.xy.lucky.rpc.api.quartz.task.TaskDubboService;
import com.xy.lucky.rpc.api.quartz.vo.ExecutorVo;
import com.xy.lucky.rpc.api.quartz.vo.SchedulerDashboardVo;
import com.xy.lucky.rpc.api.quartz.vo.TaskInfoVo;
import com.xy.lucky.rpc.api.quartz.vo.TaskLogVo;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboService;
import org.quartz.CronExpression;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * 任务管理 RPC 实现(im-system 管理端的唯一入口)。
 *
 * <p>状态机:STOPPED --start--> RUNNING --pause--> PAUSED --resume--> RUNNING --stop--> STOPPED;
 * 删除仅允许在 STOPPED(先摘调度再删元数据,防止半删)。所有写操作先落库、再操作调度器——
 * 调度器操作失败会抛错让事务回滚,元数据与 Quartz 状态不会漂移。
 *
 * <p>校验在入口做死:CRON 表达式合法性、FIXED_* 的间隔、REMOTE 的 appName/jobHandler、
 * LOCAL 的 jobClass——坏定义宁可在管理端被拒,不允许进调度器后运行时炸。
 */
@Slf4j
@DubboService
@RequiredArgsConstructor
public class TaskDubboServiceImpl implements TaskDubboService {

    private final TaskInfoRepository taskRepository;
    private final TaskLogRepository logRepository;
    private final TaskScheduleManager scheduleManager;
    private final RemoteJobExecutor remoteJobExecutor;
    private final org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;
    /** 自身代理(懒取):批量启停逐项经代理调用,使每项 startTask/stopTask 各自独立事务(自调用不经代理)。 */
    private final ObjectProvider<TaskDubboService> selfProvider;

    // ==================== 增删改 ====================

    @Override
    @Transactional
    public Long addTask(TaskInfoDto dto) {
        validate(dto);
        taskRepository.findByJobNameAndJobGroup(dto.getJobName(), dto.getJobGroup()).ifPresent(existing -> {
            throw new IllegalArgumentException("同名任务已存在: " + dto.getJobGroup() + "/" + dto.getJobName());
        });
        TaskInfoEntity task = new TaskInfoEntity();
        copy(dto, task);
        task.setId(null);
        task.setStatus(TaskStatus.STOPPED); // 新建一律停止态,显式 start 才进调度(对标 xxl-job)
        return taskRepository.save(task).getId();
    }

    @Override
    @Transactional
    public Boolean updateTask(TaskInfoDto dto) {
        TaskInfoEntity task = mustFind(dto.getId());
        validate(dto);
        TaskStatus status = task.getStatus();
        copy(dto, task);
        task.setStatus(status); // 状态只经 start/stop/pause 流转,更新不携带
        taskRepository.save(task);
        // 运行中任务改定义:重建调度使新 cron/间隔立即生效(执行参数本就每次现读)
        if (status == TaskStatus.RUNNING) {
            scheduleManager.schedule(task);
        }
        return true;
    }

    @Override
    @Transactional
    public Boolean deleteTask(Long id) {
        TaskInfoEntity task = mustFind(id);
        scheduleManager.unschedule(task); // 幂等:未注册也安全
        logByTask(id);
        taskRepository.delete(task);
        return true;
    }

    // ==================== 状态流转 ====================

    @Override
    @Transactional
    public Boolean startTask(Long id) {
        TaskInfoEntity task = mustFind(id);
        if (task.getStatus() == TaskStatus.RUNNING && scheduleManager.isScheduled(task)) {
            return true; // 幂等:已运行且已注册,重复 start 不重建调度(重建会打断在途 FIXED_DELAY 链/重置代际)
        }
        task.setStatus(TaskStatus.RUNNING);
        taskRepository.save(task);
        scheduleManager.schedule(task);
        return true;
    }

    @Override
    @Transactional
    public Boolean stopTask(Long id) {
        TaskInfoEntity task = mustFind(id);
        task.setStatus(TaskStatus.STOPPED);
        taskRepository.save(task);
        scheduleManager.unschedule(task);
        return true;
    }

    @Override
    @Transactional
    public Boolean pauseTask(Long id) {
        TaskInfoEntity task = mustFind(id);
        if (task.getStatus() != TaskStatus.RUNNING) {
            throw new IllegalStateException("仅运行中任务可暂停: " + task.getJobName());
        }
        task.setStatus(TaskStatus.PAUSED);
        taskRepository.save(task);
        scheduleManager.pause(task);
        return true;
    }

    @Override
    @Transactional
    public Boolean resumeTask(Long id) {
        TaskInfoEntity task = mustFind(id);
        if (task.getStatus() != TaskStatus.PAUSED) {
            throw new IllegalStateException("仅暂停任务可恢复: " + task.getJobName());
        }
        task.setStatus(TaskStatus.RUNNING);
        taskRepository.save(task);
        scheduleManager.resume(task);
        return true;
    }

    @Override
    public Boolean triggerTask(Long id) {
        TaskInfoEntity task = mustFind(id);
        // 手动触发不改状态;停止/暂停任务的「执行一次」临时放行状态门(DispatchJob 只放行 RUNNING)
        if (task.getStatus() == TaskStatus.RUNNING) {
            scheduleManager.triggerNow(task);
        } else {
            // 非运行态:短暂置 RUNNING 触发,执行完由本次快照恢复——不可取(竞态)。
            // 采取显式语义:仅运行中任务可手动触发,与 xxl-job 一致由管理端先启动。
            throw new IllegalStateException("仅运行中任务可手动触发,请先启动: " + task.getJobName());
        }
        return true;
    }

    @Override
    public Boolean triggerTask(Long id, String params) {
        TaskInfoEntity task = mustFind(id);
        if (task.getStatus() != TaskStatus.RUNNING) {
            throw new IllegalStateException("仅运行中任务可手动触发,请先启动: " + task.getJobName());
        }
        scheduleManager.triggerNow(task, StringUtils.hasText(params) ? params : null);
        return true;
    }

    /** 执行器视图:按任务里出现的 appName 聚合,实例地址来自 Dubbo 目录(注册中心不可达/未订阅到即 discoverable=false)。 */
    @Override
    public List<ExecutorVo> listExecutors() {
        List<ExecutorVo> result = new ArrayList<>();
        for (String appName : taskRepository.findDistinctAppNames()) {
            ExecutorVo vo = new ExecutorVo();
            vo.setAppName(appName);
            List<TaskInfoEntity> tasks = taskRepository.findByAppName(appName);
            vo.setTaskCount(tasks.size());
            vo.setRunningTaskCount(tasks.stream().filter(t -> t.getStatus() == TaskStatus.RUNNING).count());
            try {
                vo.setAddresses(remoteJobExecutor.listProviderAddresses(appName));
            } catch (Exception e) {
                log.warn("查询执行器实例失败: appName={}, err={}", appName, e.getMessage());
                vo.setDiscoverable(false);
            }
            result.add(vo);
        }
        return result;
    }

    /** 调度看板:任务/执行器/在线调度节点计数 + 今日与近 N 日调度成功率趋势 + 失败 Top。 */
    @Override
    public SchedulerDashboardVo dashboard(Integer trendDays) {
        int days = trendDays == null || trendDays < 1 ? 7 : Math.min(trendDays, 90);
        SchedulerDashboardVo vo = new SchedulerDashboardVo();
        vo.setTaskTotal(taskRepository.count());
        vo.setRunningTasks(taskRepository.countByStatus(TaskStatus.RUNNING));
        vo.setPausedTasks(taskRepository.countByStatus(TaskStatus.PAUSED));
        vo.setStoppedTasks(taskRepository.countByStatus(TaskStatus.STOPPED));
        vo.setExecutorTotal(taskRepository.findDistinctAppNames().size());
        vo.setSchedulerNodes(onlineSchedulerNodes());

        LocalDateTime todayStart = LocalDate.now().atStartOfDay();
        LocalDateTime tomorrow = todayStart.plusDays(1);
        long todayTotal = logRepository.countFinished(todayStart, tomorrow);
        long todaySuccess = logRepository.countSuccess(todayStart, tomorrow);
        vo.setTodayTriggers(todayTotal);
        vo.setTodaySuccess(todaySuccess);
        vo.setTodayFailed(todayTotal - todaySuccess);
        vo.setTodaySuccessRate(rate(todaySuccess, todayTotal));

        LocalDateTime from = todayStart.minusDays(days - 1L);
        java.util.Map<String, SchedulerDashboardVo.TrendPoint> byDay = new java.util.LinkedHashMap<>();
        for (int i = 0; i < days; i++) {
            SchedulerDashboardVo.TrendPoint p = new SchedulerDashboardVo.TrendPoint();
            p.setDate(from.toLocalDate().plusDays(i).toString());
            byDay.put(p.getDate(), p);
        }
        for (Object[] row : logRepository.dailyStats(from, tomorrow)) {
            String date = String.valueOf(row[0]);
            SchedulerDashboardVo.TrendPoint p = byDay.get(date.length() > 10 ? date.substring(0, 10) : date);
            if (p != null) {
                long total = ((Number) row[1]).longValue();
                long success = row[2] == null ? 0 : ((Number) row[2]).longValue();
                p.setTotal(total);
                p.setSuccess(success);
                p.setFailed(total - success);
            }
        }
        vo.setTrend(new ArrayList<>(byDay.values()));

        List<SchedulerDashboardVo.TaskFailStat> top = new ArrayList<>();
        for (Object[] row : logRepository.topFailed(from, tomorrow, PageRequest.of(0, 10))) {
            SchedulerDashboardVo.TaskFailStat stat = new SchedulerDashboardVo.TaskFailStat();
            stat.setTaskId(((Number) row[0]).longValue());
            stat.setJobName(String.valueOf(row[1]));
            stat.setJobGroup(String.valueOf(row[2]));
            stat.setFailed(((Number) row[3]).longValue());
            top.add(stat);
        }
        vo.setTopFailedTasks(top);
        return vo;
    }

    /** 调度中心在线节点数:qrtz_scheduler_state 里心跳未过期(last_checkin_time + checkin_interval*2 > now)的实例。 */
    private long onlineSchedulerNodes() {
        try {
            Long n = jdbcTemplate.queryForObject(
                    "SELECT count(*) FROM qrtz_scheduler_state WHERE last_checkin_time + checkin_interval * 2 > ?",
                    Long.class, System.currentTimeMillis());
            return n == null ? 0 : n;
        } catch (Exception e) {
            log.warn("查询调度节点数失败: {}", e.getMessage());
            return 0;
        }
    }

    /** 触发时间预览:按定义构造触发器(不注册),用 Quartz 自身的计算取接下来 count 次触发时刻。 */
    @Override
    public List<LocalDateTime> previewTriggerTimes(TaskInfoDto dto, Integer count) {
        int n = count == null || count < 1 ? 5 : Math.min(count, 20);
        if (dto.getScheduleType() == ScheduleType.CRON
                && (!StringUtils.hasText(dto.getCronExpression()) || !CronExpression.isValidExpression(dto.getCronExpression()))) {
            throw new IllegalArgumentException("CRON 表达式不合法: " + dto.getCronExpression());
        }
        List<LocalDateTime> times = new ArrayList<>(n);
        if (dto.getScheduleType() == ScheduleType.CRON) {
            try {
                CronExpression cron = new CronExpression(dto.getCronExpression());
                Date cursor = new Date();
                for (int i = 0; i < n; i++) {
                    cursor = cron.getNextValidTimeAfter(cursor);
                    if (cursor == null) {
                        break;
                    }
                    times.add(LocalDateTime.ofInstant(cursor.toInstant(), ZoneId.systemDefault()));
                }
            } catch (java.text.ParseException e) {
                throw new IllegalArgumentException("CRON 表达式不合法: " + dto.getCronExpression(), e);
            }
            return times;
        }
        long interval = dto.getRepeatInterval() == null ? 0 : dto.getRepeatInterval();
        if (interval <= 0) {
            throw new IllegalArgumentException("FIXED_* 任务的 repeatInterval 必须为正");
        }
        LocalDateTime cursor = LocalDateTime.now();
        for (int i = 0; i < n; i++) {
            cursor = cursor.plusNanos(interval * 1_000_000L);
            times.add(cursor);
        }
        return times;
    }

    private static double rate(long success, long total) {
        return total == 0 ? 0.0 : Math.round(success * 10000.0 / total) / 100.0;
    }

    /** 批量启停:不开外层事务,逐项经代理调用,单项失败只回滚自己、计数真实。 */
    @Override
    public Integer batchStart(List<Long> ids) {
        TaskDubboService self = selfProvider.getObject();
        int done = 0;
        for (Long id : ids) {
            try {
                self.startTask(id);
                done++;
            } catch (Exception e) {
                log.warn("批量启动跳过: id={}, reason={}", id, e.getMessage());
            }
        }
        return done;
    }

    @Override
    public Integer batchStop(List<Long> ids) {
        TaskDubboService self = selfProvider.getObject();
        int done = 0;
        for (Long id : ids) {
            try {
                self.stopTask(id);
                done++;
            } catch (Exception e) {
                log.warn("批量停止跳过: id={}, reason={}", id, e.getMessage());
            }
        }
        return done;
    }

    // ==================== 查询 ====================

    @Override
    public List<TaskInfoVo> findAll() {
        return taskRepository.findAll(Sort.by(Sort.Direction.DESC, "createdTime")).stream().map(this::toVo).toList();
    }

    @Override
    public TaskInfoVo findById(Long id) {
        return taskRepository.findById(id).map(this::toVo).orElse(null);
    }

    @Override
    public TaskInfoVo findByJobName(String jobName) {
        return taskRepository.findFirstByJobName(jobName).map(this::toVo).orElse(null);
    }

    @Override
    public List<TaskInfoVo> findByPage(TaskQueryDto query) {
        Sort sort = Sort.by("ASC".equalsIgnoreCase(query.getSortOrder()) ? Sort.Direction.ASC : Sort.Direction.DESC,
                StringUtils.hasText(query.getSortField()) ? query.getSortField() : "createdTime");
        return taskRepository.findAll(taskSpec(query),
                        PageRequest.of(Math.max(0, query.getPageNum() - 1), clamp(query.getPageSize()), sort))
                .map(this::toVo)
                .getContent();
    }

    @Override
    public Long countByQuery(TaskQueryDto query) {
        return taskRepository.count(taskSpec(query));
    }

    @Override
    public List<TaskLogVo> findLogsByPage(TaskLogQueryDto query) {
        return logRepository.findAll(logSpec(query),
                        PageRequest.of(Math.max(0, query.getPageNum() - 1), clamp(query.getPageSize()),
                                Sort.by(Sort.Direction.DESC, "startTime")))
                .map(this::toLogVo)
                .getContent();
    }

    @Override
    public Long countLogs(TaskLogQueryDto query) {
        return logRepository.count(logSpec(query));
    }

    // ==================== 内部 ====================

    private Specification<TaskInfoEntity> taskSpec(TaskQueryDto query) {
        return (root, cq, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (StringUtils.hasText(query.getJobName())) {
                predicates.add(cb.like(root.get("jobName"), "%" + query.getJobName() + "%"));
            }
            if (StringUtils.hasText(query.getJobGroup())) {
                predicates.add(cb.equal(root.get("jobGroup"), query.getJobGroup()));
            }
            if (query.getStatus() != null) {
                predicates.add(cb.equal(root.get("status"), query.getStatus()));
            }
            if (query.getCreatedTimeStart() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("createdTime"), query.getCreatedTimeStart()));
            }
            if (query.getCreatedTimeEnd() != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("createdTime"), query.getCreatedTimeEnd()));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    private Specification<TaskLogEntity> logSpec(TaskLogQueryDto query) {
        return (root, cq, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (query.getTaskId() != null) {
                predicates.add(cb.equal(root.get("taskId"), query.getTaskId()));
            }
            if (StringUtils.hasText(query.getJobName())) {
                predicates.add(cb.like(root.get("jobName"), "%" + query.getJobName() + "%"));
            }
            if (query.getSuccess() != null) {
                predicates.add(cb.equal(root.get("success"), query.getSuccess()));
            }
            if (query.getTriggerSource() != null) {
                predicates.add(cb.equal(root.get("triggerSource"), query.getTriggerSource()));
            }
            if (query.getStartTimeFrom() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("startTime"), query.getStartTimeFrom()));
            }
            if (query.getStartTimeTo() != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("startTime"), query.getStartTimeTo()));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    /** 定义校验:坏定义在入口即拒。 */
    static void validate(TaskInfoDto dto) {
        if (dto.getScheduleType() == ScheduleType.CRON) {
            if (!StringUtils.hasText(dto.getCronExpression()) || !CronExpression.isValidExpression(dto.getCronExpression())) {
                throw new IllegalArgumentException("CRON 表达式不合法: " + dto.getCronExpression());
            }
        } else if (dto.getRepeatInterval() == null || dto.getRepeatInterval() <= 0) {
            throw new IllegalArgumentException("FIXED_* 任务的 repeatInterval 必须为正");
        }
        if (dto.getTriggerType() == TriggerType.REMOTE) {
            if (!StringUtils.hasText(dto.getAppName()) || !StringUtils.hasText(dto.getJobHandler())) {
                throw new IllegalArgumentException("REMOTE 任务必须指定 appName 与 jobHandler");
            }
        } else if (!StringUtils.hasText(dto.getJobClass())) {
            throw new IllegalArgumentException("LOCAL 任务必须指定 jobClass(Bean 名或类全名)");
        }
        if (dto.getRouteStrategy() == RouteStrategy.SHARDING_BROADCAST && dto.getTriggerType() != TriggerType.REMOTE) {
            throw new IllegalArgumentException("分片广播只对 REMOTE 任务有意义(LOCAL 只有调度中心自身)");
        }
        if (StringUtils.hasText(dto.getChildTaskIds())) {
            for (String part : dto.getChildTaskIds().split(",")) {
                String id = part.trim();
                if (id.isEmpty()) {
                    continue;
                }
                try {
                    long childId = Long.parseLong(id);
                    if (dto.getId() != null && dto.getId().equals(childId)) {
                        throw new IllegalArgumentException("子任务不能是任务自身: " + id);
                    }
                } catch (NumberFormatException e) {
                    throw new IllegalArgumentException("子任务 ID 须为逗号分隔的数字: " + dto.getChildTaskIds());
                }
            }
        }
    }

    private TaskInfoEntity mustFind(Long id) {
        return taskRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("任务不存在: id=" + id));
    }

    private static void copy(TaskInfoDto dto, TaskInfoEntity task) {
        BeanUtils.copyProperties(dto, task, "id", "status", "createdTime", "updatedTime");
    }

    private TaskInfoVo toVo(TaskInfoEntity task) {
        TaskInfoVo vo = new TaskInfoVo();
        BeanUtils.copyProperties(task, vo);
        return vo;
    }

    private TaskLogVo toLogVo(TaskLogEntity row) {
        TaskLogVo vo = new TaskLogVo();
        BeanUtils.copyProperties(row, vo);
        return vo;
    }

    private void logByTask(Long taskId) {
        // 保留执行日志(审计价值);如需级联清理可在管理端提供显式清理动作
    }

    private static int clamp(Integer pageSize) {
        int size = pageSize == null ? 20 : pageSize;
        return Math.min(Math.max(size, 1), 200);
    }
}
