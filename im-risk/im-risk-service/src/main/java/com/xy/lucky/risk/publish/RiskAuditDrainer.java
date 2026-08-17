package com.xy.lucky.risk.publish;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xy.lucky.risk.decider.RedisRiskAuditPublisher;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 消费各业务模块内嵌决策器发布到 Redis 的审计事件（键 {@code im:risk:audit:pending}），批量落库到
 * {@code im_risk_event}。把审计写入集中在 im-risk，业务模块热路径只做一次 Redis LPUSH。
 */
@Slf4j
@Component
public class RiskAuditDrainer {

    private static final String AUDIT_LIST_KEY = RedisRiskAuditPublisher.AUDIT_LIST_KEY;
    private static final int MAX_PER_TICK = 512;
    private static final String INSERT_SQL = """
            INSERT INTO im_risk_event
              (event_id, scene, user_id, device_id, ip, target_id, action, risk_level,
               score, reason_code, risk_tags, matched_rule_ids, decision_micros, create_time)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT (event_id) DO NOTHING
            """;

    private final StringRedisTemplate redisTemplate;
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public RiskAuditDrainer(StringRedisTemplate redisTemplate, JdbcTemplate jdbcTemplate) {
        this.redisTemplate = redisTemplate;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Scheduled(fixedDelayString = "${lucky.im.risk.audit-drain-interval:1s}")
    public void drain() {
        List<Map<String, Object>> batch = new ArrayList<>(MAX_PER_TICK);
        try {
            for (int index = 0; index < MAX_PER_TICK; index++) {
                String raw = redisTemplate.opsForList().rightPop(AUDIT_LIST_KEY);
                if (raw == null) {
                    break;
                }
                batch.add(objectMapper.readValue(raw, Map.class));
            }
            if (!batch.isEmpty()) {
                write(batch);
            }
        } catch (Exception exception) {
            log.warn("消费风控审计事件失败，已消费 {} 条: reason={}", batch.size(), exception.getMessage());
        }
    }

    private void write(List<Map<String, Object>> batch) {
        jdbcTemplate.batchUpdate(INSERT_SQL, batch, batch.size(), (statement, event) -> {
            statement.setString(1, str(event.get("eventId")));
            statement.setString(2, str(event.get("scene")));
            Object userId = event.get("userId");
            if (userId == null) {
                statement.setNull(3, java.sql.Types.BIGINT);
            } else {
                statement.setLong(3, ((Number) userId).longValue());
            }
            statement.setString(4, str(event.get("deviceId")));
            statement.setString(5, str(event.get("ip")));
            statement.setString(6, str(event.get("targetId")));
            statement.setString(7, str(event.get("action")));
            statement.setString(8, str(event.get("riskLevel")));
            statement.setInt(9, event.get("score") == null ? 0 : ((Number) event.get("score")).intValue());
            statement.setString(10, str(event.get("reasonCode")));
            statement.setString(11, String.valueOf(event.getOrDefault("riskTags", "[]")));
            statement.setString(12, String.valueOf(event.getOrDefault("matchedRuleIds", "[]")));
            statement.setLong(13, event.get("decisionMicros") == null ? 0 : ((Number) event.get("decisionMicros")).longValue());
            long createdAt = event.get("createdAt") == null ? System.currentTimeMillis()
                    : ((Number) event.get("createdAt")).longValue();
            statement.setTimestamp(14, new Timestamp(createdAt));
        });
    }

    private static String str(Object value) {
        return value == null ? null : String.valueOf(value);
    }
}
