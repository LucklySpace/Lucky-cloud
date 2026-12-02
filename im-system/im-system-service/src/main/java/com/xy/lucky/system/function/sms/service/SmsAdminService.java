package com.xy.lucky.system.function.sms.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.framework.common.service.AdminPageSupport;
import com.xy.lucky.system.function.sms.domain.ImSmsSendLogPo;
import com.xy.lucky.system.function.sms.dto.SmsAdminVo;
import com.xy.lucky.system.function.sms.dto.SmsQuery;
import com.xy.lucky.system.function.sms.mapper.ImSmsSendLogMapper;
import lombok.RequiredArgsConstructor;
import org.apache.commons.codec.digest.DigestUtils;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.function.Consumer;

/**
 * 短信管理后台服务：发送记录分页查询 + 统计看板聚合（业务库 im-core，只读）。
 *
 * <p>手机号查询以 SHA-256 摘要精确匹配（管理员输入完整号 → 服务端哈希），
 * 返回视图不含 phone_hash，只暴露脱敏号。统计支持时间区间，默认近 7 天。
 */
@Service
@RequiredArgsConstructor
public class SmsAdminService {

    private static final int DEFAULT_TREND_DAYS = 7;
    private static final int TOP_ERROR_LIMIT = 10;
    private static final String STATUS_SENT = "SENT";

    private final ImSmsSendLogMapper mapper;

    // ==================== 发送记录 ====================

    public Page<ImSmsSendLogPo> pageRecords(SmsQuery query) {
        QueryWrapper<ImSmsSendLogPo> wrapper = new QueryWrapper<ImSmsSendLogPo>()
                .eq("deleted", false)
                .eq(StringUtils.hasText(query.phone()), "phone_hash", hash(query.phone()))
                .eq(StringUtils.hasText(query.taskId()), "task_id", trim(query.taskId()))
                .eq(StringUtils.hasText(query.scene()), "scene", trim(query.scene()))
                .eq(StringUtils.hasText(query.lane()), "lane", trim(query.lane()))
                .eq(StringUtils.hasText(query.channel()), "channel", trim(query.channel()))
                .eq(StringUtils.hasText(query.status()), "status", trim(query.status()))
                .ge(query.startTime() != null, "create_time", query.startTime())
                .le(query.endTime() != null, "create_time", query.endTime())
                .orderByDesc("create_time", "id");
        AdminPageSupport.likeKeyword(wrapper, query.keyword(), "task_id", "phone_masked", "error_code", "channel");
        return AdminPageSupport.page(mapper, wrapper, query);
    }

    public SmsAdminVo.Record toVo(ImSmsSendLogPo po) {
        return new SmsAdminVo.Record(
                po.getId(), po.getTaskId(), po.getPhoneMasked(), po.getCountryCode(), po.getScene(),
                po.getLane(), po.getChannel(), po.getStatus(), po.getAttempts(), po.getErrorCode(),
                po.getErrorMsg(), po.getClientIp(), po.getDeviceId(),
                po.getAcceptedAt(), po.getSentAt(), po.getCreateTime());
    }

    // ==================== 统计看板 ====================

    public SmsAdminVo.Dashboard dashboard(LocalDateTime start, LocalDateTime end) {
        LocalDateTime from = start != null ? start
                : LocalDate.now().minusDays(DEFAULT_TREND_DAYS - 1L).atStartOfDay();
        LocalDateTime to = end != null ? end : LocalDate.now().atTime(LocalTime.MAX);
        Consumer<QueryWrapper<ImSmsSendLogPo>> range = w -> w.eq("deleted", false)
                .ge("create_time", from).le("create_time", to);

        return new SmsAdminVo.Dashboard(overview(range), channels(range), topErrors(range), trend(range));
    }

    private SmsAdminVo.Overview overview(Consumer<QueryWrapper<ImSmsSendLogPo>> range) {
        long total = count(range, null);
        long sent = count(range, STATUS_SENT);
        long failed = count(range, "FAILED");
        long dead = count(range, "DEAD");
        long expired = count(range, "EXPIRED");
        long pending = count(range, "ACCEPTED");
        return new SmsAdminVo.Overview(total, sent, failed, dead, expired, pending, rate(sent, total));
    }

    private List<SmsAdminVo.ChannelStat> channels(Consumer<QueryWrapper<ImSmsSendLogPo>> range) {
        QueryWrapper<ImSmsSendLogPo> w = new QueryWrapper<>();
        range.accept(w);
        w.select("channel AS channel",
                        "count(*) AS cnt",
                        "sum(case when status = 'SENT' then 1 else 0 end) AS sent")
                .isNotNull("channel").ne("channel", "")
                .groupBy("channel").orderByDesc("cnt");
        return mapper.selectMaps(w).stream().map(m -> {
            long cnt = asLong(m.get("cnt"));
            long sent = asLong(m.get("sent"));
            return new SmsAdminVo.ChannelStat(str(m.get("channel")), cnt, sent, rate(sent, cnt));
        }).toList();
    }

    private List<SmsAdminVo.ErrorStat> topErrors(Consumer<QueryWrapper<ImSmsSendLogPo>> range) {
        QueryWrapper<ImSmsSendLogPo> w = new QueryWrapper<>();
        range.accept(w);
        w.select("error_code AS error_code", "count(*) AS cnt")
                .isNotNull("error_code").ne("error_code", "")
                .groupBy("error_code").orderByDesc("cnt").last("limit " + TOP_ERROR_LIMIT);
        return mapper.selectMaps(w).stream()
                .map(m -> new SmsAdminVo.ErrorStat(str(m.get("error_code")), asLong(m.get("cnt"))))
                .toList();
    }

    private List<SmsAdminVo.TrendPoint> trend(Consumer<QueryWrapper<ImSmsSendLogPo>> range) {
        QueryWrapper<ImSmsSendLogPo> w = new QueryWrapper<>();
        range.accept(w);
        w.select("to_char(create_time, 'YYYY-MM-DD') AS d",
                        "count(*) AS cnt",
                        "sum(case when status = 'SENT' then 1 else 0 end) AS sent")
                .groupBy("d").orderByAsc("d");
        return mapper.selectMaps(w).stream()
                .map(m -> new SmsAdminVo.TrendPoint(str(m.get("d")), asLong(m.get("cnt")), asLong(m.get("sent"))))
                .toList();
    }

    private long count(Consumer<QueryWrapper<ImSmsSendLogPo>> range, String status) {
        QueryWrapper<ImSmsSendLogPo> w = new QueryWrapper<>();
        range.accept(w);
        if (status != null) {
            w.eq("status", status);
        }
        return mapper.selectCount(w);
    }

    // ==================== helpers ====================

    /** null 安全：QueryWrapper.eq 的条件参数是<b>先求值</b>的，无过滤时也会走到这里。 */
    static String hash(String phone) {
        return StringUtils.hasText(phone) ? DigestUtils.sha256Hex(phone.trim()) : null;
    }

    private static String trim(String s) {
        return s == null ? null : s.trim();
    }

    /** 成功率百分比（保留两位）。 */
    private static double rate(long sent, long total) {
        return total == 0 ? 0.0 : Math.round(sent * 10000.0 / total) / 100.0;
    }

    private static long asLong(Object v) {
        return v instanceof Number n ? n.longValue() : 0L;
    }

    private static String str(Object v) {
        return v == null ? "" : v.toString();
    }
}
