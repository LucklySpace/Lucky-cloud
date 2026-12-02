package com.xy.lucky.rpc.api.quartz.task;

import com.xy.lucky.rpc.api.quartz.dto.TaskInfoDto;
import com.xy.lucky.rpc.api.quartz.dto.TaskLogQueryDto;
import com.xy.lucky.rpc.api.quartz.dto.TaskQueryDto;
import com.xy.lucky.rpc.api.quartz.vo.TaskInfoVo;
import com.xy.lucky.rpc.api.quartz.vo.ExecutorVo;
import com.xy.lucky.rpc.api.quartz.vo.SchedulerDashboardVo;
import com.xy.lucky.rpc.api.quartz.vo.TaskLogVo;
import org.apache.dubbo.common.constants.LoadbalanceRules;
import org.apache.dubbo.config.annotation.DubboService;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 任务管理 Dubbo 服务接口
 *
 * @author Lucky
 */
@DubboService(
        interfaceClass = TaskDubboService.class,
        loadbalance = LoadbalanceRules.ROUND_ROBIN
)
public interface TaskDubboService {

    /**
     * 添加任务
     *
     * @param taskInfoDto 任务信息
     * @return 任务ID
     */
    Long addTask(TaskInfoDto taskInfoDto);

    /**
     * 更新任务
     *
     * @param taskInfoDto 任务信息
     * @return 是否成功
     */
    Boolean updateTask(TaskInfoDto taskInfoDto);

    /**
     * 启动任务
     *
     * @param id 任务ID
     * @return 是否成功
     */
    Boolean startTask(Long id);

    /**
     * 停止任务
     *
     * @param id 任务ID
     * @return 是否成功
     */
    Boolean stopTask(Long id);

    /**
     * 删除任务
     *
     * @param id 任务ID
     * @return 是否成功
     */
    Boolean deleteTask(Long id);

    /**
     * 立即触发一次任务
     *
     * @param id 任务ID
     * @return 是否成功
     */
    Boolean triggerTask(Long id);

    /**
     * 查询所有任务
     *
     * @return 任务列表
     */
    List<TaskInfoVo> findAll();

    /**
     * 根据ID查询任务
     *
     * @param id 任务ID
     * @return 任务信息
     */
    TaskInfoVo findById(Long id);

    /**
     * 分页查询任务
     *
     * @param queryDto 查询条件
     * @return 任务列表
     */
    List<TaskInfoVo> findByPage(TaskQueryDto queryDto);

    /**
     * 根据任务名称查询
     *
     * @param jobName 任务名称
     * @return 任务信息
     */
    TaskInfoVo findByJobName(String jobName);

    /**
     * 批量启动任务
     *
     * @param ids 任务ID列表
     * @return 成功数量
     */
    Integer batchStart(List<Long> ids);

    /**
     * 批量停止任务
     *
     * @param ids 任务ID列表
     * @return 成功数量
     */
    Integer batchStop(List<Long> ids);

    /**
     * 暂停任务
     *
     * @param id 任务ID
     * @return 是否成功
     */
    Boolean pauseTask(Long id);

    /**
     * 任务总数(与 findByPage 同条件,补齐分页契约的 total)。
     */
    Long countByQuery(TaskQueryDto queryDto);

    /**
     * 执行日志分页。
     */
    List<TaskLogVo> findLogsByPage(TaskLogQueryDto queryDto);

    /**
     * 执行日志总数(与 findLogsByPage 同条件)。
     */
    Long countLogs(TaskLogQueryDto queryDto);

    /**
     * 恢复任务
     *
     * @param id 任务ID
     * @return 是否成功
     */
    Boolean resumeTask(Long id);

    /**
     * 执行一次(带参数覆盖，对标 xxl-job「执行一次」弹层的任务参数)：{@code params} 非空时本次调用用它替代任务定义的
     * jobData(仅本次，不改定义)。
     */
    Boolean triggerTask(Long id, String params);

    /** 执行器列表(按任务里出现的 appName 聚合，实例地址来自 Dubbo 注册中心目录)。 */
    List<ExecutorVo> listExecutors();

    /** 调度看板(任务/执行器/节点计数 + 今日与近 N 日调度成功率趋势 + 失败 Top)。 */
    SchedulerDashboardVo dashboard(Integer trendDays);

    /**
     * 预览接下来的触发时间(对标 xxl-job「下次触发时间」)：按 dto 的 scheduleType/cron/interval 计算，
     * 不落库；CRON 非法抛 IllegalArgumentException。
     */
    List<LocalDateTime> previewTriggerTimes(TaskInfoDto dto, Integer count);
}
