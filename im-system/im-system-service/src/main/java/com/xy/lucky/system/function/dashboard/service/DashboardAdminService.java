package com.xy.lucky.system.function.dashboard.service;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xy.lucky.system.function.dashboard.dto.DashboardOverviewVo;
import com.xy.lucky.system.function.group.mapper.ImGroupAdminMapper;
import com.xy.lucky.system.function.leaf.mapper.IdMetaInfoAdminMapper;
import com.xy.lucky.system.function.message.mapper.ImGroupMessageAdminMapper;
import com.xy.lucky.system.function.message.mapper.ImPrivateMessageAdminMapper;
import com.xy.lucky.system.function.message.mapper.ImSessionAdminMapper;
import com.xy.lucky.system.function.monitor.dto.MonitorOverviewVo;
import com.xy.lucky.system.function.monitor.service.MonitorAdminService;
import com.xy.lucky.system.function.notice.mapper.ImSystemNoticeAdminMapper;
import com.xy.lucky.system.function.oss.mapper.ImOssFileAdminMapper;
import com.xy.lucky.system.function.sticker.mapper.StickerAdminMapper;
import com.xy.lucky.system.function.user.mapper.ImUserAdminMapper;
import java.time.LocalDate;
import java.time.LocalDateTime;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class DashboardAdminService {

    private final ImUserAdminMapper userMapper;
    private final ImGroupAdminMapper groupMapper;
    private final ImPrivateMessageAdminMapper privateMessageMapper;
    private final ImGroupMessageAdminMapper groupMessageMapper;
    private final ImSessionAdminMapper sessionMapper;
    private final ImOssFileAdminMapper ossFileMapper;
    private final StickerAdminMapper stickerMapper;
    private final ImSystemNoticeAdminMapper systemNoticeMapper;
    private final IdMetaInfoAdminMapper leafMetaInfoMapper;
    private final MonitorAdminService monitorAdminService;
    private final JdbcTemplate imJdbcTemplate;
    private volatile DashboardOverviewVo cachedOverview;
    private volatile long cachedAt;

    @Value("${lucky.im.system.dashboard.cache-ttl-ms:3000}")
    private long cacheTtlMs;

    public DashboardAdminService(
            ImUserAdminMapper userMapper,
            ImGroupAdminMapper groupMapper,
            ImPrivateMessageAdminMapper privateMessageMapper,
            ImGroupMessageAdminMapper groupMessageMapper,
            ImSessionAdminMapper sessionMapper,
            ImOssFileAdminMapper ossFileMapper,
            StickerAdminMapper stickerMapper,
            ImSystemNoticeAdminMapper systemNoticeMapper,
            IdMetaInfoAdminMapper leafMetaInfoMapper,
            MonitorAdminService monitorAdminService,
            @Qualifier("imDataSource") DataSource imDataSource
    ) {
        this.userMapper = userMapper;
        this.groupMapper = groupMapper;
        this.privateMessageMapper = privateMessageMapper;
        this.groupMessageMapper = groupMessageMapper;
        this.sessionMapper = sessionMapper;
        this.ossFileMapper = ossFileMapper;
        this.stickerMapper = stickerMapper;
        this.systemNoticeMapper = systemNoticeMapper;
        this.leafMetaInfoMapper = leafMetaInfoMapper;
        this.monitorAdminService = monitorAdminService;
        this.imJdbcTemplate = new JdbcTemplate(imDataSource);
    }

    public DashboardOverviewVo overview() {
        long now = System.currentTimeMillis();
        DashboardOverviewVo cached = cachedOverview;
        if (cached != null && now - cachedAt < cacheTtlMs) {
            return cached;
        }
        synchronized (this) {
            cached = cachedOverview;
            now = System.currentTimeMillis();
            if (cached != null && now - cachedAt < cacheTtlMs) {
                return cached;
            }
            DashboardOverviewVo overview = loadOverview();
            cachedOverview = overview;
            cachedAt = now;
            return overview;
        }
    }

    private DashboardOverviewVo loadOverview() {
        LocalDateTime today = LocalDate.now().atStartOfDay();
        LocalDateTime tomorrow = today.plusDays(1);
        long privateMessages = count(privateMessageMapper);
        long groupMessages = count(groupMessageMapper);
        long todayPrivateMessages = countIm("""
                SELECT COUNT(*) FROM im_private_message
                WHERE deleted = false AND create_time >= ? AND create_time < ?
                """, today, tomorrow);
        long todayGroupMessages = countIm("""
                SELECT COUNT(*) FROM im_group_message
                WHERE deleted = false AND create_time >= ? AND create_time < ?
                """, today, tomorrow);
        MonitorOverviewVo monitor = monitorAdminService.overview();
        return new DashboardOverviewVo(
                count(userMapper),
                count(groupMapper),
                countIm("""
                        SELECT COUNT(DISTINCT user_id) FROM im_auth_token
                        WHERE deleted = false AND issued_at >= ? AND issued_at < ?
                        """, today, tomorrow),
                privateMessages,
                groupMessages,
                privateMessages + groupMessages,
                todayPrivateMessages,
                todayGroupMessages,
                todayPrivateMessages + todayGroupMessages,
                count(sessionMapper),
                count(ossFileMapper),
                countIm("""
                        SELECT COUNT(*) FROM im_oss_file
                        WHERE create_time >= ? AND create_time < ?
                        """, today, tomorrow),
                countIm("SELECT COALESCE(SUM(file_size), 0) FROM im_oss_file"),
                count(stickerMapper),
                count(systemNoticeMapper),
                countIm("""
                        SELECT COUNT(*) FROM im_friend_apply
                        WHERE deleted = false AND apply_status = 0
                        """),
                countIm("""
                        SELECT COUNT(*) FROM im_group_apply
                        WHERE deleted = false AND invite_status = 0
                        """),
                countIm("""
                        SELECT COUNT(*) FROM im_content_review_task
                        WHERE deleted = false AND review_status = 0
                        """),
                countIm("""
                        SELECT COUNT(*) FROM im_content_review_task
                        WHERE deleted = false AND review_status = 0 AND risk_level >= 3
                        """),
                countIm("""
                        SELECT COUNT(*) FROM im_risk_user_ban
                        WHERE deleted = false AND status = 1 AND (ban_until IS NULL OR ban_until > now())
                        """),
                countIm("""
                        SELECT
                          (SELECT COUNT(*) FROM im_risk_login_rule WHERE deleted = false AND status = 1) +
                          (SELECT COUNT(*) FROM im_risk_rate_limit_rule WHERE deleted = false AND status = 1) +
                          (SELECT COUNT(*) FROM im_risk_ip_rule WHERE deleted = false AND status = 1)
                        """),
                countIm("""
                        SELECT COUNT(*) FROM im_push_task
                        WHERE deleted = false AND status = 'PENDING'
                        """),
                countIm("""
                        SELECT COUNT(*) FROM im_push_task
                        WHERE deleted = false AND status = 'FAILED'
                        """),
                countIm("""
                        SELECT COUNT(*) FROM im_push_attempt
                        WHERE status = 'SENT' AND create_time >= ? AND create_time < ?
                        """, today, tomorrow),
                countIm("""
                        SELECT COUNT(*) FROM im_push_attempt
                        WHERE status IN ('FAILED', 'INVALID_TOKEN') AND create_time >= ? AND create_time < ?
                        """, today, tomorrow),
                countIm("SELECT COUNT(*) FROM im_app WHERE deleted = false"),
                countIm("""
                        SELECT COUNT(*) FROM im_app_release
                        WHERE deleted = false AND release_status = 1
                        """),
                countIm("""
                        SELECT COUNT(*) FROM im_app_release_asset
                        WHERE deleted = false AND status = 1
                        """),
                countIm("""
                        SELECT COUNT(*) FROM im_i18n_language
                        WHERE deleted = false AND status = 1
                        """),
                countIm("""
                        SELECT COUNT(*) FROM im_i18n_namespace
                        WHERE deleted = false AND status = 1
                        """),
                countIm("""
                        SELECT COUNT(*) FROM im_i18n_message
                        WHERE deleted = false AND review_status = 0
                        """),
                count(leafMetaInfoMapper),
                monitor.serviceCount(),
                monitor.instanceCount(),
                monitor.connectNodes(),
                monitor.connections()
        );
    }

    private long count(BaseMapper<?> mapper) {
        Long total = mapper.selectCount(null);
        return total == null ? 0L : total;
    }

    private long countIm(String sql, Object... args) {
        Long value = imJdbcTemplate.queryForObject(sql, Long.class, args);
        return value == null ? 0L : value;
    }
}
