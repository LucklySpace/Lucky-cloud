package com.xy.lucky.quartz.core;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.quartz.JobExecutionContext;
import org.quartz.JobKey;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * 阻塞处理策略的两块「事实来源」(对标 xxl-job 阻塞策略,但落在调度中心集群维度):
 *
 * <ol>
 *   <li><b>集群级在途执行</b>:Quartz JDBC JobStore 的 {@code qrtz_fired_triggers} 表记录全集群每次触发的
 *       ACQUIRED→EXECUTING 生命周期(执行结束即删行),这就是「同任务此刻是否还有别的执行在跑」的权威视图,
 *       不必自建心跳/注册表。{@link #inFlightAhead} 只认<b>比自己更早</b>被抢到的触发(FIRED_TIME/ENTRY_ID 全序),
 *       避免两节点几乎同时触发时互相看见对方、双双丢弃导致谁也不跑;</li>
 *   <li><b>本节点在途执行体</b>:{@code DispatchJob.LOCAL_IN_FLIGHT} 记录本进程内正在跑的执行 Future(含超时后仍在跑的),
 *       COVER_EARLY 据此中断本地上一轮。跨节点无法中断(调度中心不持有执行器线程),只能记日志退化为并行。</li>
 * </ol>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ClusterExecutionGuard {

    private final JdbcTemplate jdbcTemplate;

    /**
     * 集群内是否有<b>先于本次</b>触发、且仍在途(ACQUIRED/EXECUTING)的同任务执行。
     *
     * @param context 本次触发上下文(取自身 fireInstanceId 排除)
     * @return 在途执行所在实例名(用于日志);无则 null
     */
    public String inFlightAhead(JobExecutionContext context) {
        JobKey key = context.getJobDetail().getKey();
        String schedName = schedulerName(context);
        long myFiredTime = context.getFireTime() == null ? System.currentTimeMillis() : context.getFireTime().getTime();
        String myEntry = context.getFireInstanceId();
        try {
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                    "SELECT entry_id, instance_name, fired_time FROM qrtz_fired_triggers "
                            + "WHERE sched_name = ? AND job_name = ? AND job_group = ? AND state IN ('ACQUIRED','EXECUTING')",
                    schedName, key.getName(), key.getGroup());
            for (Map<String, Object> row : rows) {
                String entry = String.valueOf(row.get("entry_id"));
                if (entry.equals(myEntry)) {
                    continue;
                }
                long firedTime = ((Number) row.get("fired_time")).longValue();
                // 全序:更早触发的在前;同一毫秒按 entry_id 字典序兜底,保证两方判定一致(只有一方让路)
                boolean ahead = firedTime < myFiredTime || (firedTime == myFiredTime && entry.compareTo(myEntry) < 0);
                if (ahead) {
                    return String.valueOf(row.get("instance_name"));
                }
            }
            return null;
        } catch (Exception e) {
            // 判定失败按「无在途」处理:宁可并行也不静默吞掉一次调度(fail-open)
            log.warn("查询集群在途执行失败,按无在途处理: job={}, err={}", key, e.getMessage());
            return null;
        }
    }

    private static String schedulerName(JobExecutionContext context) {
        try {
            return context.getScheduler().getSchedulerName();
        } catch (Exception e) {
            return "";
        }
    }
}
