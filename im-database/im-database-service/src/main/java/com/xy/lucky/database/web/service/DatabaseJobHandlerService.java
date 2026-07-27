package com.xy.lucky.database.web.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xy.lucky.database.web.mapper.ImOfflineMessagePoMapper;
import com.xy.lucky.domain.po.ImOfflineMessagePo;
import com.xy.lucky.rpc.api.quartz.handler.JobHandlerService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboService;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;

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
    private static final int DELETE_BATCH = 5000;

    private final ImOfflineMessagePoMapper offlineMessageMapper;

    @Override
    public String execute(String handlerName, String params) {
        return switch (handlerName) {
            case "cleanExpiredOfflineMessages" -> cleanExpiredOfflineMessages(params);
            default -> throw new IllegalArgumentException("未知处理器: " + handlerName);
        };
    }

    /**
     * 清理过期离线消息:已过 expire_time 的,以及超过保留期(created_time 早于 retainDays)的。
     * 后者兜底「死账号永不拉取」的堆积——离线消息拉走即删,但从不上线的账号不会触发拉取。
     *
     * @param params JSON,如 {"retainDays":30};缺省 30 天
     */
    private String cleanExpiredOfflineMessages(String params) {
        int retainDays = intParam(params, "retainDays", 30);
        if (retainDays < 1) {
            throw new IllegalArgumentException("retainDays 必须 ≥ 1(误配 0/负数会清空全部离线消息)");
        }
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime createdBefore = now.minusDays(retainDays);

        long total = 0;
        int deleted;
        do {
            LambdaQueryWrapper<ImOfflineMessagePo> wrapper = new LambdaQueryWrapper<ImOfflineMessagePo>()
                    .and(w -> w.lt(ImOfflineMessagePo::getExpireTime, now)
                            .or()
                            .lt(ImOfflineMessagePo::getCreatedTime, createdBefore))
                    .last("LIMIT " + DELETE_BATCH);
            deleted = offlineMessageMapper.delete(wrapper);
            total += deleted;
        } while (deleted == DELETE_BATCH);

        String summary = "清理过期离线消息 " + total + " 条(retainDays=" + retainDays + ")";
        log.info("[job] {}", summary);
        return summary;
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
