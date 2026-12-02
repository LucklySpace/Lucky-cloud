package com.xy.lucky.database.web.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.xy.lucky.database.web.mapper.ImOfflineMessagePoMapper;
import com.xy.lucky.database.web.utils.DateTimeUtils;
import com.xy.lucky.domain.po.ImOfflineMessagePo;
import com.xy.lucky.rpc.api.quartz.handler.JobContext;
import com.xy.lucky.rpc.api.quartz.handler.JobHandlerService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboService;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * im-database 的分布式任务执行器(im-quartz REMOTE 任务经 Dubbo 泛化调用到此;
 * group=应用名,与调度中心的 appName 路由约定一致)。
 *
 * <p>handlerName 在此注册表分发(等价 xxl-job 的 @XxlJob 注册表)。失败一律抛异常——
 * 调度中心据此判定失败并按任务定义重试/告警,靠返回串区分成败不可靠。
 *
 * <p>im-database 是全部业务表的唯一 owner,数据维护类任务(过期清理/归档)的执行器放这里,
 * 其他服务无需为清理再开库权限。
 */
@Slf4j
@RequiredArgsConstructor
@DubboService(interfaceClass = JobHandlerService.class, group = "im-database")
public class DatabaseJobHandlerService implements JobHandlerService {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    /** 单批删除上限:大表清理分批走,避免长事务/锁放大(循环批删至无行可删)。 */
    static final int DELETE_BATCH = 5000;

    private final ImOfflineMessagePoMapper offlineMessageMapper;

    @Override
    public String execute(String handlerName, String params) {
        return switch (handlerName) {
            case "cleanExpiredOfflineMessages" -> cleanExpiredOfflineMessages(params);
            case "echo" -> echo(params);
            case "sleep" -> sleep(params);
            default -> throw new IllegalArgumentException("未知处理器: " + handlerName);
        };
    }

    /**
     * 清理过期离线消息:已过 expire_time 的,以及超过保留期(created_time 早于 retainDays)的。
     * 后者兜底「死账号永不拉取」的堆积——离线消息拉走即删,但从不上线的账号不会触发拉取。
     *
     * <p>PostgreSQL 不支持 {@code DELETE ... LIMIT},分批走「查 id 批 → 按 id 批删」(与
     * {@code ImOfflineMessageService#cleanupExpiredMessagesInternal} 同一写法);时间基准 UTC,
     * 与写入侧(im-message 以 UTC 写 created_time/expire_time、本服务 MetaObjectHandler 亦为 UTC)同口径。
     *
     * @param params JSON,如 {"retainDays":30};缺省 30 天
     */
    String cleanExpiredOfflineMessages(String params) {
        int retainDays = intParam(params, "retainDays", 30);
        if (retainDays < 1) {
            throw new IllegalArgumentException("retainDays 必须 ≥ 1(误配 0/负数会清空全部离线消息)");
        }
        LocalDateTime now = DateTimeUtils.getUtcLocalDateTime();
        LocalDateTime createdBefore = now.minusDays(retainDays);

        long total = 0;
        while (true) {
            List<Long> ids = offlineMessageMapper.selectList(new LambdaQueryWrapper<ImOfflineMessagePo>()
                            .select(ImOfflineMessagePo::getId)
                            .and(w -> w.lt(ImOfflineMessagePo::getExpireTime, now)
                                    .or()
                                    .lt(ImOfflineMessagePo::getCreatedTime, createdBefore))
                            .orderByAsc(ImOfflineMessagePo::getId)
                            .last("limit " + DELETE_BATCH))
                    .stream()
                    .map(ImOfflineMessagePo::getId)
                    .filter(Objects::nonNull)
                    .toList();
            if (ids.isEmpty()) {
                break;
            }
            total += offlineMessageMapper.deleteBatchIds(ids);
            if (ids.size() < DELETE_BATCH) {
                break;
            }
        }

        String summary = "清理过期离线消息 " + total + " 条(retainDays=" + retainDays + ")";
        log.info("[job] {}", summary);
        return summary;
    }

    /**
     * 诊断处理器(对标 xxl-job 的 demo/shardingJobHandler):回显本实例节点、分片上下文与参数,
     * 供运维在后台「执行一次」验证路由/分片广播/参数下发链路,不落任何数据。
     */
    String echo(String params) {
        String node = java.lang.management.ManagementFactory.getRuntimeMXBean().getName();
        String summary = "echo@" + node + " shard=" + JobContext.shardIndex() + "/" + JobContext.shardTotal()
                + " taskId=" + JobContext.taskId() + " logId=" + JobContext.logId()
                + " params=" + (StringUtils.hasText(params) ? params : "-");
        log.info("[job] {}", summary);
        return summary;
    }

    /** 诊断处理器:睡眠 {"seconds":n}(默认 5,上限 300),供验证超时/阻塞策略;响应中断。 */
    String sleep(String params) {
        int seconds = Math.min(300, Math.max(0, intParam(params, "seconds", 5)));
        try {
            Thread.sleep(seconds * 1000L);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("sleep interrupted", e);
        }
        return "slept " + seconds + "s shard=" + JobContext.shardIndex() + "/" + JobContext.shardTotal();
    }

    private static int intParam(String params, String key, int defaultValue) {
        if (!StringUtils.hasText(params)) {
            return defaultValue;
        }
        try {
            JsonNode node = MAPPER.readTree(params).path(key);
            return node.isInt() || node.isTextual() ? Integer.parseInt(node.asText()) : defaultValue;
        } catch (Exception e) {
            throw new IllegalArgumentException("任务参数不是合法 JSON: " + params);
        }
    }
}
