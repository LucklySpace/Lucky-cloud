package com.xy.lucky.risk.report;

import com.xy.lucky.rpc.api.risk.dto.RiskAppealCommand;
import com.xy.lucky.rpc.api.risk.dto.RiskAppealReceipt;
import com.xy.lucky.rpc.api.risk.dto.RiskReportCommand;
import com.xy.lucky.rpc.api.risk.dto.RiskReportReceipt;
import com.xy.lucky.rpc.api.risk.enums.ReportReason;
import com.xy.lucky.rpc.api.risk.enums.ReportTargetType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@EnabledIfSystemProperty(named = "risk.integration", matches = "true")
class RiskReportServiceIntegrationTest {

    private JdbcTemplate jdbcTemplate;
    private RiskReportService service;

    @BeforeEach
    void setUp() {
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                System.getProperty("risk.integration.jdbc-url"),
                System.getProperty("risk.integration.username", "lucky"),
                System.getProperty("risk.integration.password", "lucky"));
        jdbcTemplate = new JdbcTemplate(dataSource);
        service = new RiskReportService(jdbcTemplate);
        jdbcTemplate.update("DELETE FROM im_report_evidence");
        jdbcTemplate.update("DELETE FROM im_report");
        jdbcTemplate.update("DELETE FROM im_risk_case");
        jdbcTemplate.update("DELETE FROM im_risk_appeal");
        jdbcTemplate.update("DELETE FROM im_risk_punishment");
        jdbcTemplate.update("DELETE FROM im_user_data WHERE user_id BETWEEN 99001 AND 99003");
        jdbcTemplate.update("DELETE FROM im_user WHERE user_id BETWEEN 99001 AND 99003");
        for (long userId = 99001; userId <= 99003; userId++) {
            jdbcTemplate.update("""
                    INSERT INTO im_user (user_id, user_name, user_status) VALUES (?, ?, 1)
                    """, userId, "risk-test-" + userId);
        }
    }

    @Test
    void reportShouldBeIdempotentAggregateCaseAndFreezeEvidence() {
        RiskReportCommand firstCommand = new RiskReportCommand(
                "request-1", 99001L, ReportTargetType.USER, "99002", ReportReason.FRAUD, "疑似诈骗");

        RiskReportReceipt first = service.submit(firstCommand);
        RiskReportReceipt duplicate = service.submit(firstCommand);
        RiskReportReceipt aggregated = service.submit(new RiskReportCommand(
                "request-2", 99003L, ReportTargetType.USER, "99002", ReportReason.SPAM, "重复骚扰"));

        assertThat(duplicate).isEqualTo(first);
        assertThat(aggregated.caseId()).isEqualTo(first.caseId());
        assertThat(jdbcTemplate.queryForObject(
                "SELECT report_count FROM im_risk_case WHERE id = ?", Integer.class, first.caseId())).isEqualTo(2);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT length(content_hash) FROM im_report_evidence WHERE report_id = ?", Integer.class,
                first.reportId())).isEqualTo(64);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT snapshot ->> 'userId' FROM im_report_evidence WHERE report_id = ?", String.class,
                first.reportId())).isEqualTo("99002");
        assertThatThrownBy(() -> service.submit(new RiskReportCommand(
                "request-self", 99001L, ReportTargetType.USER, "99001", ReportReason.OTHER, null)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void appealShouldBeIdempotentAndOnlyAcceptPunishmentOwner() {
        Long punishmentId = jdbcTemplate.queryForObject("""
                INSERT INTO im_risk_punishment
                    (user_id, punishment_type, action, reason, evidence, appeal_status, status)
                VALUES (99001, 'MUTE', 'REJECT', 'test', '{}', 'NONE', 1)
                RETURNING id
                """, Long.class);
        RiskAppealCommand command = new RiskAppealCommand("appeal-1", punishmentId, 99001L, "请求复核");

        RiskAppealReceipt first = service.appeal(command);
        RiskAppealReceipt duplicate = service.appeal(command);

        assertThat(duplicate).isEqualTo(first);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT appeal_status FROM im_risk_punishment WHERE id = ?", String.class, punishmentId))
                .isEqualTo("PENDING");
        assertThatThrownBy(() -> service.appeal(new RiskAppealCommand(
                "appeal-other", punishmentId, 99002L, "不是本人的处罚")))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
