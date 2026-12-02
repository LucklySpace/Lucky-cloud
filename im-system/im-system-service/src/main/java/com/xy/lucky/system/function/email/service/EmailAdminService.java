package com.xy.lucky.system.function.email.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.general.exception.BusinessException;
import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.system.framework.common.service.AdminPageSupport;
import com.xy.lucky.system.function.email.domain.ImEmailSendLogPo;
import com.xy.lucky.system.function.email.dto.EmailAdminVo;
import com.xy.lucky.system.function.email.dto.EmailQuery;
import com.xy.lucky.system.function.email.mapper.ImEmailSendLogMapper;
import com.xy.lucky.system.function.imconfig.dto.ImConfigRequest;
import com.xy.lucky.system.function.imconfig.dto.ImConfigVo;
import com.xy.lucky.system.function.imconfig.service.ImConfigAdminService;
import com.xy.lucky.system.function.notify.NotificationAdminClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.codec.digest.DigestUtils;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * 邮件管理后台：发送记录分页 + 统计看板（业务库 im-core，只读）+ 渠道（SMTP）配置读写（im_config {@code notify.email}）。
 * 对齐主流邮件服务控制台：日志 / 统计 / SMTP 设置 / 测试发送（测试发送复用通知模板测试发送）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EmailAdminService {

    static final String CONFIG_KEY = "notify.email";
    private static final int DEFAULT_TREND_DAYS = 7;
    private static final String STATUS_SENT = "SENT";
    private static final String STATUS_FAILED = "FAILED";
    private static final ObjectMapper MAPPER = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    private final ImEmailSendLogMapper mapper;
    private final ImConfigAdminService imConfigAdminService;
    private final NotificationAdminClient notificationAdminClient;

    // ==================== 发送记录 ====================

    public Page<ImEmailSendLogPo> pageRecords(EmailQuery query) {
        QueryWrapper<ImEmailSendLogPo> wrapper = new QueryWrapper<ImEmailSendLogPo>()
                .eq("deleted", false)
                .eq(StringUtils.hasText(query.email()), "email_hash", hash(query.email()))
                .eq(StringUtils.hasText(query.taskId()), "task_id", trim(query.taskId()))
                .eq(StringUtils.hasText(query.templateCode()), "template_code", trim(query.templateCode()))
                .eq(StringUtils.hasText(query.scene()), "scene", trim(query.scene()))
                .eq(StringUtils.hasText(query.status()), "status", trim(query.status()))
                .ge(query.startTime() != null, "create_time", query.startTime())
                .le(query.endTime() != null, "create_time", query.endTime())
                .orderByDesc("create_time", "id");
        AdminPageSupport.likeKeyword(wrapper, query.keyword(), "task_id", "email_masked", "subject", "template_code");
        return AdminPageSupport.page(mapper, wrapper, query);
    }

    public EmailAdminVo.Record toVo(ImEmailSendLogPo po) {
        return new EmailAdminVo.Record(po.getId(), po.getTaskId(), po.getEmailMasked(), po.getTemplateCode(),
                po.getScene(), po.getSubject(), po.getStatus(), po.getErrorMsg(), po.getSentAt(), po.getCreateTime());
    }

    // ==================== 统计看板 ====================

    public EmailAdminVo.Dashboard dashboard(LocalDateTime start, LocalDateTime end) {
        LocalDateTime from = start != null ? start
                : LocalDate.now().minusDays(DEFAULT_TREND_DAYS - 1L).atStartOfDay();
        LocalDateTime to = end != null ? end : LocalDate.now().atTime(LocalTime.MAX);
        Consumer<QueryWrapper<ImEmailSendLogPo>> range = w -> w.eq("deleted", false)
                .ge("create_time", from).le("create_time", to);

        long total = count(range, null);
        long sent = count(range, STATUS_SENT);
        long failed = count(range, STATUS_FAILED);
        return new EmailAdminVo.Dashboard(new EmailAdminVo.Overview(total, sent, failed, rate(sent, total)),
                templates(range), trend(range));
    }

    private List<EmailAdminVo.TemplateStat> templates(Consumer<QueryWrapper<ImEmailSendLogPo>> range) {
        QueryWrapper<ImEmailSendLogPo> w = new QueryWrapper<>();
        range.accept(w);
        w.select("template_code AS template_code",
                        "count(*) AS cnt",
                        "sum(case when status = 'SENT' then 1 else 0 end) AS sent")
                .isNotNull("template_code").ne("template_code", "")
                .groupBy("template_code").orderByDesc("cnt");
        return mapper.selectMaps(w).stream().map(m -> {
            long cnt = asLong(m.get("cnt"));
            long sent = asLong(m.get("sent"));
            return new EmailAdminVo.TemplateStat(str(m.get("template_code")), cnt, sent, rate(sent, cnt));
        }).toList();
    }

    private List<EmailAdminVo.TrendPoint> trend(Consumer<QueryWrapper<ImEmailSendLogPo>> range) {
        QueryWrapper<ImEmailSendLogPo> w = new QueryWrapper<>();
        range.accept(w);
        w.select("to_char(create_time, 'YYYY-MM-DD') AS d",
                        "count(*) AS cnt",
                        "sum(case when status = 'SENT' then 1 else 0 end) AS sent")
                .groupBy("d").orderByAsc("d");
        return mapper.selectMaps(w).stream()
                .map(m -> new EmailAdminVo.TrendPoint(str(m.get("d")), asLong(m.get("cnt")), asLong(m.get("sent"))))
                .toList();
    }

    private long count(Consumer<QueryWrapper<ImEmailSendLogPo>> range, String status) {
        QueryWrapper<ImEmailSendLogPo> w = new QueryWrapper<>();
        range.accept(w);
        if (status != null) {
            w.eq("status", status);
        }
        return mapper.selectCount(w);
    }

    // ==================== 渠道配置（im_config notify.email） ====================

    public EmailAdminVo.ChannelView channel() {
        EmailAdminVo.ChannelConfig stored = loadConfig();
        var status = notificationAdminClient.emailStatus();
        return new EmailAdminVo.ChannelView(mask(stored), status.orElse(null), status.isPresent());
    }

    /** 保存：密码留空/掩码沿用已存值；host/from/port 基本校验；落库并发布快照（im-push 30s 内生效）。 */
    public EmailAdminVo.ChannelView saveChannel(EmailAdminVo.ChannelConfig incoming) {
        EmailAdminVo.ChannelConfig merged = incoming == null ? new EmailAdminVo.ChannelConfig() : incoming;
        EmailAdminVo.ChannelConfig stored = loadConfig();
        if (!StringUtils.hasText(merged.getPassword()) || EmailAdminVo.SECRET_MASK.equals(merged.getPassword())) {
            merged.setPassword(stored.getPassword());
        }
        validate(merged);
        String json;
        try {
            json = MAPPER.writeValueAsString(merged);
        } catch (Exception e) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "配置序列化失败: " + e.getMessage());
        }
        imConfigAdminService.update(new ImConfigRequest(CONFIG_KEY, null, json, null, null, null));
        log.info("event=system.email action=save-channel status=ok enabled={} host={} port={} ssl={}",
                merged.getEnabled(), merged.getHost(), merged.getPort(), merged.getSsl());
        return channel();
    }

    static void validate(EmailAdminVo.ChannelConfig c) {
        if (c.getPort() != null && (c.getPort() < 1 || c.getPort() > 65535)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "SMTP 端口须在 1-65535: " + c.getPort());
        }
        if (Boolean.TRUE.equals(c.getEnabled()) && !StringUtils.hasText(c.getHost())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "启用邮件渠道须填写 SMTP 主机（或留空 enabled 走 im-push yml）");
        }
        if (StringUtils.hasText(c.getFrom()) && !c.getFrom().contains("@")) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "发件人须为邮箱地址（可带显示名）: " + c.getFrom());
        }
    }

    private EmailAdminVo.ChannelConfig loadConfig() {
        String json = imConfigAdminService.list().stream()
                .filter(c -> CONFIG_KEY.equals(c.configKey())).findFirst()
                .map(ImConfigVo::configValue).orElse(null);
        if (!StringUtils.hasText(json) || "{}".equals(json.trim())) {
            return new EmailAdminVo.ChannelConfig();
        }
        try {
            return MAPPER.readValue(json, EmailAdminVo.ChannelConfig.class);
        } catch (Exception e) {
            log.warn("event=system.email action=load-channel status=unparsable err={}", e.getMessage());
            return new EmailAdminVo.ChannelConfig();
        }
    }

    static EmailAdminVo.ChannelConfig mask(EmailAdminVo.ChannelConfig c) {
        c.setPassword(StringUtils.hasText(c.getPassword()) ? EmailAdminVo.SECRET_MASK : null);
        return c;
    }

    // ==================== helpers ====================

    /** 与 im-push EmailSendLogRecorder 同一归一口径：trim + 小写后 SHA-256；null 安全（eq 条件参数先求值）。 */
    static String hash(String email) {
        return StringUtils.hasText(email) ? DigestUtils.sha256Hex(email.trim().toLowerCase(Locale.ROOT)) : null;
    }

    private static String trim(String s) {
        return s == null ? null : s.trim();
    }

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
