package com.xy.lucky.system.function.risk.service;

import com.xy.lucky.system.function.risk.dto.RiskDashboardVo;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import javax.sql.DataSource;

@Service
public class RiskDashboardService {

    private final JdbcTemplate imJdbcTemplate;

    public RiskDashboardService(@Qualifier("imDataSource") DataSource imDataSource) {
        this.imJdbcTemplate = new JdbcTemplate(imDataSource);
    }

    public RiskDashboardVo overview() {
        Summary summary = imJdbcTemplate.queryForObject("""
                SELECT COUNT(*) AS decision_total,
                       COUNT(*) FILTER (WHERE action IN ('CHALLENGE','REVIEW','THROTTLE','REJECT','BAN'))
                           AS intercepted_total,
                       COALESCE(percentile_cont(0.95) WITHIN GROUP (ORDER BY decision_micros), 0)::bigint AS p95
                FROM im_risk_event
                WHERE create_time >= CURRENT_TIMESTAMP - INTERVAL '24 hours'
                """, (rs, rowNum) -> new Summary(
                rs.getLong("decision_total"), rs.getLong("intercepted_total"), rs.getLong("p95")));
        long pendingCases = count("SELECT COUNT(*) FROM im_risk_case WHERE status IN ('OPEN','PROCESSING')");
        long pendingAppeals = count("SELECT COUNT(*) FROM im_risk_appeal WHERE status = 'PENDING'");
        List<RiskDashboardVo.TrendPoint> trend = imJdbcTemplate.query("""
                SELECT date_trunc('hour', create_time) AS bucket,
                       COUNT(*) FILTER (WHERE action IN ('ALLOW','RECORD')) AS allowed,
                       COUNT(*) FILTER (WHERE action IN ('CHALLENGE','REVIEW','THROTTLE')) AS reviewed,
                       COUNT(*) FILTER (WHERE action IN ('REJECT','BAN')) AS rejected
                FROM im_risk_event
                WHERE create_time >= CURRENT_TIMESTAMP - INTERVAL '24 hours'
                GROUP BY bucket ORDER BY bucket
                """, (rs, rowNum) -> new RiskDashboardVo.TrendPoint(
                rs.getTimestamp("bucket").toLocalDateTime(), rs.getLong("allowed"),
                rs.getLong("reviewed"), rs.getLong("rejected")));
        List<RiskDashboardVo.SceneDistribution> scenes = imJdbcTemplate.query("""
                SELECT scene, COUNT(*) AS total,
                       COUNT(*) FILTER (WHERE action IN ('CHALLENGE','REVIEW','THROTTLE','REJECT','BAN'))
                           AS intercepted
                FROM im_risk_event
                WHERE create_time >= CURRENT_TIMESTAMP - INTERVAL '24 hours'
                GROUP BY scene ORDER BY total DESC
                """, (rs, rowNum) -> new RiskDashboardVo.SceneDistribution(
                rs.getString("scene"), rs.getLong("total"), rs.getLong("intercepted")));
        long total = summary == null ? 0 : summary.total();
        long intercepted = summary == null ? 0 : summary.intercepted();
        double rate = total == 0 ? 0 : Math.round(intercepted * 10_000.0 / total) / 100.0;
        return new RiskDashboardVo(total, intercepted, rate, pendingCases, pendingAppeals,
                summary == null ? 0 : summary.p95(), List.copyOf(trend), List.copyOf(scenes), LocalDateTime.now());
    }

    private long count(String sql) {
        Long value = imJdbcTemplate.queryForObject(sql, Long.class);
        return value == null ? 0 : value;
    }

    private record Summary(long total, long intercepted, long p95) {
    }
}
