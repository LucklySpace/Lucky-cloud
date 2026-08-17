package com.xy.lucky.risk.report;

import com.xy.lucky.rpc.api.risk.dto.RiskAppealCommand;
import com.xy.lucky.rpc.api.risk.dto.RiskAppealReceipt;
import com.xy.lucky.rpc.api.risk.dto.RiskPunishmentView;
import com.xy.lucky.rpc.api.risk.dto.RiskReportCommand;
import com.xy.lucky.rpc.api.risk.dto.RiskReportReceipt;
import com.xy.lucky.rpc.api.risk.enums.ReportReason;
import com.xy.lucky.rpc.api.risk.enums.ReportTargetType;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class RiskReportService {

    private static final int MAX_REQUEST_ID_LENGTH = 64;
    private static final int MAX_TARGET_ID_LENGTH = 128;
    private static final int MAX_DESCRIPTION_LENGTH = 500;
    private static final int MAX_APPEAL_LENGTH = 1000;

    private final JdbcTemplate jdbcTemplate;

    @Transactional
    public RiskReportReceipt submit(RiskReportCommand command) {
        validate(command);
        lock("report:" + command.reporterId() + ':' + command.requestId());
        RiskReportReceipt existing = findReport(command.reporterId(), command.requestId());
        if (existing != null) {
            return existing;
        }

        Evidence evidence = snapshot(command.targetType(), command.targetId(), command.reporterId());
        short priority = priority(command.reason());
        Long caseId = jdbcTemplate.queryForObject("""
                INSERT INTO im_risk_case
                    (case_no, target_type, target_id, priority, status, report_count, create_time, update_time)
                VALUES (?, ?, ?, ?, 'OPEN', 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                ON CONFLICT (target_type, target_id) WHERE status IN ('OPEN', 'PROCESSING')
                DO UPDATE SET report_count = im_risk_case.report_count + 1,
                              priority = GREATEST(im_risk_case.priority, EXCLUDED.priority),
                              update_time = CURRENT_TIMESTAMP
                RETURNING id
                """, Long.class, UUID.randomUUID().toString(), command.targetType().name(),
                command.targetId(), priority);
        Long reportId = jdbcTemplate.queryForObject("""
                INSERT INTO im_report
                    (request_id, reporter_id, target_type, target_id, reason_code, description, case_id,
                     status, create_time, update_time)
                VALUES (?, ?, ?, ?, ?, ?, ?, 'PENDING', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                RETURNING id
                """, Long.class, command.requestId(), command.reporterId(), command.targetType().name(),
                command.targetId(), command.reason().name(), trimToNull(command.description()), caseId);
        jdbcTemplate.update("""
                INSERT INTO im_report_evidence
                    (report_id, evidence_type, snapshot, content_hash, create_time)
                VALUES (?, ?, CAST(? AS jsonb), ?, CURRENT_TIMESTAMP)
                """, reportId, command.targetType().name(), evidence.json(), sha256(evidence.json()));
        return new RiskReportReceipt(reportId, caseId, "PENDING");
    }

    @Transactional
    public RiskAppealReceipt appeal(RiskAppealCommand command) {
        validate(command);
        lock("appeal:" + command.appellantId() + ':' + command.punishmentId());
        RiskAppealReceipt existing = findAppeal(command.appellantId(), command.requestId());
        if (existing != null) {
            return existing;
        }
        Long owner = queryLong("SELECT user_id FROM im_risk_punishment WHERE id = ?", command.punishmentId());
        if (owner == null || !owner.equals(command.appellantId())) {
            throw new IllegalArgumentException("处罚记录不存在或不属于当前用户");
        }
        Long pendingId = queryLong("""
                SELECT id FROM im_risk_appeal
                WHERE punishment_id = ? AND appellant_id = ? AND status = 'PENDING'
                """, command.punishmentId(), command.appellantId());
        if (pendingId != null) {
            return new RiskAppealReceipt(pendingId, "PENDING");
        }
        Long appealId = jdbcTemplate.queryForObject("""
                INSERT INTO im_risk_appeal
                    (request_id, punishment_id, appellant_id, reason, status, create_time, update_time)
                VALUES (?, ?, ?, ?, 'PENDING', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                RETURNING id
                """, Long.class, command.requestId(), command.punishmentId(), command.appellantId(),
                command.reason().trim());
        jdbcTemplate.update("""
                UPDATE im_risk_punishment SET appeal_status = 'PENDING', update_time = CURRENT_TIMESTAMP
                WHERE id = ?
                """, command.punishmentId());
        return new RiskAppealReceipt(appealId, "PENDING");
    }

    /** 用户本人在客户端查看当前生效处罚（用于「账号限制」页与申诉入口）。 */
    public List<RiskPunishmentView> activePunishments(Long userId) {
        if (userId == null) {
            return List.of();
        }
        return jdbcTemplate.query("""
                SELECT id, punishment_type, action, reason,
                       (EXTRACT(EPOCH FROM start_time) * 1000)::bigint AS start_ms,
                       CASE WHEN expire_time IS NULL THEN NULL
                            ELSE (EXTRACT(EPOCH FROM expire_time) * 1000)::bigint END AS expire_ms,
                       appeal_status
                FROM im_risk_punishment
                WHERE user_id = ? AND status = 1 AND start_time <= CURRENT_TIMESTAMP
                  AND (expire_time IS NULL OR expire_time > CURRENT_TIMESTAMP)
                ORDER BY create_time DESC
                """, (rs, rowNum) -> new RiskPunishmentView(
                rs.getLong("id"), rs.getString("punishment_type"), rs.getString("action"),
                rs.getString("reason"), rs.getLong("start_ms"),
                (Long) rs.getObject("expire_ms"), rs.getString("appeal_status")), userId);
    }

    private RiskReportReceipt findReport(Long reporterId, String requestId) {
        List<RiskReportReceipt> rows = jdbcTemplate.query("""
                SELECT id, case_id, status FROM im_report WHERE reporter_id = ? AND request_id = ?
                """, (rs, rowNum) -> new RiskReportReceipt(
                rs.getLong("id"), rs.getLong("case_id"), rs.getString("status")), reporterId, requestId);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    private RiskAppealReceipt findAppeal(Long appellantId, String requestId) {
        List<RiskAppealReceipt> rows = jdbcTemplate.query("""
                SELECT id, status FROM im_risk_appeal WHERE appellant_id = ? AND request_id = ?
                """, (rs, rowNum) -> new RiskAppealReceipt(rs.getLong("id"), rs.getString("status")),
                appellantId, requestId);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    private Evidence snapshot(ReportTargetType targetType, String targetId, Long reporterId) {
        long numericTarget = parseTargetId(targetId);
        String json = switch (targetType) {
            case USER -> userSnapshot(numericTarget, reporterId);
            case PRIVATE_MESSAGE -> privateMessageSnapshot(numericTarget, reporterId);
            case GROUP_MESSAGE -> groupMessageSnapshot(numericTarget, reporterId);
            case GROUP -> groupSnapshot(numericTarget, reporterId);
        };
        if (json == null) {
            throw new IllegalArgumentException("举报对象不存在或当前用户无权访问");
        }
        return new Evidence(json);
    }

    private String userSnapshot(long userId, Long reporterId) {
        if (userId == reporterId) {
            throw new IllegalArgumentException("不能举报自己");
        }
        return queryText("""
                SELECT jsonb_build_object(
                    'userId', u.user_id, 'userName', u.user_name, 'userStatus', u.user_status,
                    'nickname', d.nickname, 'avatar', d.avatar, 'capturedAt', CURRENT_TIMESTAMP
                )::text
                FROM im_user u LEFT JOIN im_user_data d ON d.user_id = u.user_id
                WHERE u.user_id = ?
                """, userId);
    }

    private String privateMessageSnapshot(long messageId, Long reporterId) {
        return queryText("""
                SELECT jsonb_build_object(
                    'messageId', message_id, 'sessionId', session_id, 'fromId', from_id, 'toId', to_id,
                    'contentType', message_content_type, 'message', message, 'messageTime', message_time,
                    'extra', extra, 'deleted', deleted, 'capturedAt', CURRENT_TIMESTAMP
                )::text
                FROM im_private_message
                WHERE message_id = ? AND (from_id = ? OR to_id = ?)
                """, messageId, reporterId, reporterId);
    }

    private String groupMessageSnapshot(long messageId, Long reporterId) {
        return queryText("""
                SELECT jsonb_build_object(
                    'messageId', m.message_id, 'sessionId', m.session_id, 'fromId', m.from_id,
                    'groupId', m.group_id, 'contentType', m.message_content_type, 'message', m.message,
                    'messageTime', m.message_time, 'extra', m.extra, 'deleted', m.deleted,
                    'capturedAt', CURRENT_TIMESTAMP
                )::text
                FROM im_group_message m
                WHERE m.message_id = ? AND (
                    m.from_id = ? OR EXISTS (
                        SELECT 1 FROM im_group_member gm
                        WHERE gm.group_id = m.group_id AND gm.user_id = ?
                    )
                )
                """, messageId, reporterId, reporterId);
    }

    private String groupSnapshot(long groupId, Long reporterId) {
        return queryText("""
                SELECT jsonb_build_object(
                    'groupId', g.group_id, 'groupType', g.group_type, 'groupStatus', g.group_status,
                    'groupName', g.group_name, 'groupAvatar', g.group_avatar, 'ownerId', g.owner_id,
                    'memberCount', g.member_count, 'groupRemark', g.group_remark, 'deleted', g.deleted,
                    'capturedAt', CURRENT_TIMESTAMP
                )::text
                FROM im_group_base g
                WHERE g.group_id = ? AND EXISTS (
                    SELECT 1 FROM im_group_member gm
                    WHERE gm.group_id = g.group_id AND gm.user_id = ?
                )
                """, groupId, reporterId);
    }

    private String queryText(String sql, Object... arguments) {
        List<String> rows = jdbcTemplate.query(sql, (rs, rowNum) -> rs.getString(1), arguments);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    private Long queryLong(String sql, Object... arguments) {
        try {
            return jdbcTemplate.queryForObject(sql, Long.class, arguments);
        } catch (EmptyResultDataAccessException exception) {
            return null;
        }
    }

    private void lock(String key) {
        jdbcTemplate.query("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", resultSet -> null, key);
    }

    private static void validate(RiskReportCommand command) {
        if (command == null || command.reporterId() == null || command.targetType() == null
                || command.reason() == null) {
            throw new IllegalArgumentException("举报参数不完整");
        }
        requireText(command.requestId(), MAX_REQUEST_ID_LENGTH, "请求 ID");
        requireText(command.targetId(), MAX_TARGET_ID_LENGTH, "举报对象 ID");
        optionalText(command.description(), MAX_DESCRIPTION_LENGTH, "举报说明");
    }

    private static void validate(RiskAppealCommand command) {
        if (command == null || command.punishmentId() == null || command.appellantId() == null) {
            throw new IllegalArgumentException("申诉参数不完整");
        }
        requireText(command.requestId(), MAX_REQUEST_ID_LENGTH, "请求 ID");
        requireText(command.reason(), MAX_APPEAL_LENGTH, "申诉理由");
    }

    private static void requireText(String value, int maxLength, String name) {
        if (!StringUtils.hasText(value) || value.length() > maxLength) {
            throw new IllegalArgumentException(name + "不能为空且长度不能超过 " + maxLength);
        }
    }

    private static void optionalText(String value, int maxLength, String name) {
        if (value != null && value.length() > maxLength) {
            throw new IllegalArgumentException(name + "长度不能超过 " + maxLength);
        }
    }

    private static long parseTargetId(String value) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("举报对象 ID 非法", exception);
        }
    }

    private static short priority(ReportReason reason) {
        return switch (reason) {
            case FRAUD, ILLEGAL_CONTENT -> 4;
            case HARASSMENT, IMPERSONATION -> 3;
            case SPAM -> 2;
            case OTHER -> 1;
        };
    }

    private static String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("当前运行时不支持 SHA-256", exception);
        }
    }

    private record Evidence(String json) {
    }
}
