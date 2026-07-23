package com.xy.lucky.system.function.analytics.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.function.analytics.dto.AnalyticsDailyVo;
import com.xy.lucky.system.function.analytics.dto.AnalyticsOverviewVo;
import com.xy.lucky.system.function.rbac.dto.PageQuery;
import java.sql.Date;
import java.time.LocalDate;
import java.util.List;
import javax.sql.DataSource;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class AnalyticsAdminService {
    private final JdbcTemplate jdbcTemplate;

    public AnalyticsAdminService(@Qualifier("imDataSource") DataSource dataSource) {
        this.jdbcTemplate = new JdbcTemplate(dataSource);
    }

    public AnalyticsOverviewVo overview() {
        LocalDate today = LocalDate.now();
        long dau = count("""
                SELECT COUNT(DISTINCT user_id) FROM im_auth_token
                WHERE issued_at >= ? AND issued_at < ? AND deleted = false
                """, today, today.plusDays(1));
        long privateMessages = count("SELECT COUNT(*) FROM im_private_message WHERE deleted = false");
        long groupMessages = count("SELECT COUNT(*) FROM im_group_message WHERE deleted = false");
        long groupGrowth = count("SELECT COUNT(*) FROM im_group_base WHERE create_time >= ? AND create_time < ? AND deleted = false", today, today.plusDays(1));
        long activeGroups = count("SELECT COUNT(*) FROM im_group_base WHERE group_status = 1 AND deleted = false");
        long fileUploads = count("SELECT COUNT(*) FROM im_oss_file WHERE deleted = false");
        return new AnalyticsOverviewVo(dau, privateMessages + groupMessages, privateMessages, groupMessages, groupGrowth, activeGroups, fileUploads);
    }

    public Page<AnalyticsDailyVo> pageDaily(PageQuery query) {
        long size = Math.max(query.size(), 1);
        long current = Math.max(query.current(), 1);
        long days = Math.min(Math.max(size, 7), 90);
        long offset = (current - 1) * size;
        LocalDate end = LocalDate.now().minusDays(offset);
        LocalDate start = end.minusDays(days - 1);
        List<AnalyticsDailyVo> records = jdbcTemplate.query("""
                WITH days AS (
                    SELECT generate_series(?::date, ?::date, interval '1 day')::date AS stat_date
                ),
                token_daily AS (
                    SELECT issued_at::date AS stat_date, COUNT(DISTINCT user_id) AS dau
                    FROM im_auth_token
                    WHERE issued_at >= ? AND issued_at < ? AND deleted = false
                    GROUP BY issued_at::date
                ),
                private_daily AS (
                    SELECT create_time::date AS stat_date, COUNT(*) AS cnt
                    FROM im_private_message
                    WHERE create_time >= ? AND create_time < ? AND deleted = false
                    GROUP BY create_time::date
                ),
                group_msg_daily AS (
                    SELECT create_time::date AS stat_date, COUNT(*) AS cnt
                    FROM im_group_message
                    WHERE create_time >= ? AND create_time < ? AND deleted = false
                    GROUP BY create_time::date
                ),
                group_daily AS (
                    SELECT create_time::date AS stat_date, COUNT(*) AS cnt
                    FROM im_group_base
                    WHERE create_time >= ? AND create_time < ? AND deleted = false
                    GROUP BY create_time::date
                )
                SELECT d.stat_date,
                       COALESCE(t.dau, 0) AS dau,
                       COALESCE(p.cnt, 0) AS private_messages,
                       COALESCE(gm.cnt, 0) AS group_messages,
                       COALESCE(p.cnt, 0) + COALESCE(gm.cnt, 0) AS total_messages,
                       COALESCE(gg.cnt, 0) AS group_growth
                FROM days d
                LEFT JOIN token_daily t ON t.stat_date = d.stat_date
                LEFT JOIN private_daily p ON p.stat_date = d.stat_date
                LEFT JOIN group_msg_daily gm ON gm.stat_date = d.stat_date
                LEFT JOIN group_daily gg ON gg.stat_date = d.stat_date
                ORDER BY d.stat_date DESC
                """,
                (rs, rowNum) -> new AnalyticsDailyVo(
                        rs.getDate("stat_date").toLocalDate(),
                        rs.getLong("dau"),
                        rs.getLong("private_messages"),
                        rs.getLong("group_messages"),
                        rs.getLong("total_messages"),
                        rs.getLong("group_growth")
                ),
                Date.valueOf(start), Date.valueOf(end),
                Date.valueOf(start), Date.valueOf(end.plusDays(1)),
                Date.valueOf(start), Date.valueOf(end.plusDays(1)),
                Date.valueOf(start), Date.valueOf(end.plusDays(1)),
                Date.valueOf(start), Date.valueOf(end.plusDays(1)));
        Page<AnalyticsDailyVo> page = new Page<>(current, size, 365);
        page.setRecords(records);
        return page;
    }

    private long count(String sql, Object... args) {
        Long value = jdbcTemplate.queryForObject(sql, Long.class, args);
        return value == null ? 0L : value;
    }
}
