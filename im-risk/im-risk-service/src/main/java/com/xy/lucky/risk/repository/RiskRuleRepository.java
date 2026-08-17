package com.xy.lucky.risk.repository;

import com.xy.lucky.risk.domain.ActiveBan;
import com.xy.lucky.risk.domain.ActivePunishment;
import com.xy.lucky.risk.domain.CompiledFeatureRule;
import com.xy.lucky.risk.domain.CompiledIpRule;
import com.xy.lucky.risk.domain.CompiledRateRule;
import com.xy.lucky.risk.domain.FeatureCondition;
import com.xy.lucky.risk.domain.FeatureOperator;
import com.xy.lucky.risk.domain.IpNetwork;
import com.xy.lucky.risk.domain.RateDimension;
import com.xy.lucky.risk.domain.RiskProfile;
import com.xy.lucky.risk.domain.RiskProfiles;
import com.xy.lucky.risk.domain.RuleSnapshot;
import com.xy.lucky.rpc.api.risk.enums.RiskAction;
import com.xy.lucky.rpc.api.risk.enums.RiskScene;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Slf4j
@Repository
@RequiredArgsConstructor
public class RiskRuleRepository {

    private static final String REVISION_SQL = """
            SELECT hashtextextended(CONCAT_WS('|',
                COALESCE((SELECT EXTRACT(EPOCH FROM MAX(update_time)) * 1000 FROM im_risk_login_rule), 0),
                COALESCE((SELECT EXTRACT(EPOCH FROM MAX(update_time)) * 1000 FROM im_risk_rate_limit_rule), 0),
                COALESCE((SELECT EXTRACT(EPOCH FROM MAX(update_time)) * 1000 FROM im_risk_ip_rule), 0),
                COALESCE((SELECT EXTRACT(EPOCH FROM MAX(update_time)) * 1000 FROM im_risk_user_ban), 0),
                COALESCE((SELECT EXTRACT(EPOCH FROM MAX(update_time)) * 1000 FROM im_risk_rule), 0),
                COALESCE((SELECT EXTRACT(EPOCH FROM MAX(update_time)) * 1000 FROM im_risk_profile), 0),
                COALESCE((SELECT EXTRACT(EPOCH FROM MAX(update_time)) * 1000 FROM im_risk_punishment), 0),
                FLOOR(EXTRACT(EPOCH FROM CURRENT_TIMESTAMP) / 60)
            ), 0)
            """;

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    /**
     * 只读取各策略表的最新更新时间。分钟桶用于准时淘汰已过期画像、名单和处罚，
     * 从而避免每三秒全表重建内存快照。
     */
    public long revision() {
        Long revision = jdbcTemplate.queryForObject(REVISION_SQL, Long.class);
        return revision == null ? 0 : revision;
    }

    public RuleSnapshot load(long version) {
        EnumMap<RiskScene, List<CompiledRateRule>> rules = new EnumMap<>(RiskScene.class);
        loadLoginRules().forEach(rule -> rules.computeIfAbsent(rule.scene(), ignored -> new ArrayList<>()).add(rule));
        loadRateRules().forEach(rule -> rules.computeIfAbsent(rule.scene(), ignored -> new ArrayList<>()).add(rule));

        EnumMap<RiskScene, CompiledRateRule[]> compiled = new EnumMap<>(RiskScene.class);
        rules.forEach((scene, values) -> compiled.put(scene, values.toArray(CompiledRateRule[]::new)));
        EnumMap<RiskScene, CompiledFeatureRule[]> featureRules = loadFeatureRules();
        List<CompiledIpRule> ipRules = loadIpRules();
        return new RuleSnapshot(
                version,
                System.currentTimeMillis(),
                compiled,
                featureRules,
                ipRules.toArray(CompiledIpRule[]::new),
                loadBans(),
                loadProfiles(),
                loadPunishments()
        );
    }

    private List<CompiledRateRule> loadLoginRules() {
        String sql = """
                SELECT id, dimension, threshold, window_seconds, score, action_type
                FROM im_risk_login_rule
                WHERE status = 1 AND deleted = false
                ORDER BY action_type DESC, id
                """;
        return jdbcTemplate.query(sql, (rs, rowNum) -> new CompiledRateRule(
                rs.getLong("id"), RiskScene.LOGIN, RateDimension.parse(rs.getString("dimension")),
                rs.getInt("threshold"), rs.getInt("window_seconds"), rs.getInt("score"),
                actionOf(rs.getShort("action_type"))));
    }

    private List<CompiledRateRule> loadRateRules() {
        String sql = """
                SELECT id, biz_scene, dimension, threshold, window_seconds, score, action_type
                FROM im_risk_rate_limit_rule
                WHERE status = 1 AND deleted = false
                ORDER BY action_type DESC, id
                """;
        List<CompiledRateRule> loaded = new ArrayList<>();
        jdbcTemplate.query(sql, (RowCallbackHandler) rs -> {
            RiskScene scene = sceneOf(rs.getString("biz_scene"));
            if (scene == null) {
                log.warn("忽略无法识别的风控场景: ruleId={} scene={}", rs.getLong("id"), rs.getString("biz_scene"));
                return;
            }
            loaded.add(new CompiledRateRule(
                    rs.getLong("id"), scene, RateDimension.parse(rs.getString("dimension")),
                    rs.getInt("threshold"), rs.getInt("window_seconds"), rs.getInt("score"),
                    actionOf(rs.getShort("action_type"))));
        });
        return loaded;
    }

    private EnumMap<RiskScene, CompiledFeatureRule[]> loadFeatureRules() {
        String sql = """
                SELECT id, rule_code, biz_scene, conditions, score, action, risk_tags
                FROM im_risk_rule
                WHERE status = 1 AND deleted = false
                ORDER BY priority DESC, id
                """;
        EnumMap<RiskScene, List<CompiledFeatureRule>> grouped = new EnumMap<>(RiskScene.class);
        jdbcTemplate.query(sql, (RowCallbackHandler) rs -> {
            RiskScene scene = sceneOf(rs.getString("biz_scene"));
            if (scene == null) {
                log.warn("忽略无法识别的特征规则场景: ruleId={} scene={}", rs.getLong("id"), rs.getString("biz_scene"));
                return;
            }
            try {
                JsonNode root = objectMapper.readTree(rs.getString("conditions"));
                List<FeatureCondition> conditions = new ArrayList<>();
                for (JsonNode node : root) {
                    conditions.add(new FeatureCondition(
                            node.path("feature").asText(),
                            FeatureOperator.parse(node.path("operator").asText()),
                            node.path("value").isMissingNode() ? null : node.path("value").asText()));
                }
                CompiledFeatureRule rule = new CompiledFeatureRule(
                        rs.getLong("id"), rs.getString("rule_code"), scene,
                        conditions.toArray(FeatureCondition[]::new), rs.getInt("score"),
                        RiskAction.valueOf(rs.getString("action")), tags(rs.getArray("risk_tags")));
                grouped.computeIfAbsent(scene, ignored -> new ArrayList<>()).add(rule);
            } catch (RuntimeException exception) {
                log.warn("忽略非法风控特征规则: ruleId={} reason={}", rs.getLong("id"), exception.getMessage());
            }
        });
        EnumMap<RiskScene, CompiledFeatureRule[]> result = new EnumMap<>(RiskScene.class);
        grouped.forEach((scene, rules) -> result.put(scene, rules.toArray(CompiledFeatureRule[]::new)));
        return result;
    }

    private List<CompiledIpRule> loadIpRules() {
        String sql = """
                SELECT id, ip_value, ip_type, action_type
                FROM im_risk_ip_rule
                WHERE status = 1 AND deleted = false
                  AND (expire_at IS NULL OR expire_at > CURRENT_TIMESTAMP)
                ORDER BY ip_type DESC, id
                """;
        List<CompiledIpRule> loaded = new ArrayList<>();
        jdbcTemplate.query(sql, (RowCallbackHandler) rs -> addIpRule(loaded, rs));
        return loaded;
    }

    private void addIpRule(List<CompiledIpRule> target, ResultSet rs) throws SQLException {
        try {
            target.add(new CompiledIpRule(
                    rs.getLong("id"),
                    IpNetwork.parse(rs.getString("ip_value")),
                    rs.getShort("ip_type") == 2,
                    actionOf(rs.getShort("action_type")),
                    rs.getString("ip_value")));
        } catch (RuntimeException exception) {
            log.warn("忽略非法 IP 风控规则: ruleId={} value={} reason={}",
                    rs.getLong("id"), rs.getString("ip_value"), exception.getMessage());
        }
    }

    private Map<Long, ActiveBan> loadBans() {
        String sql = """
                SELECT user_id, ban_type
                FROM im_risk_user_ban
                WHERE status = 1 AND deleted = false
                  AND (ban_until IS NULL OR ban_until > CURRENT_TIMESTAMP)
                """;
        Map<Long, Integer> grouped = new HashMap<>();
        jdbcTemplate.query(sql, (RowCallbackHandler) rs -> grouped.merge(
                rs.getLong("user_id"), 1 << rs.getShort("ban_type"), (left, right) -> left | right));
        Map<Long, ActiveBan> result = new HashMap<>(grouped.size());
        grouped.forEach((userId, typeMask) -> result.put(userId, new ActiveBan(userId, typeMask)));
        return result;
    }

    private RiskProfiles loadProfiles() {
        String sql = """
                SELECT subject_type, subject_key, risk_score, risk_tags
                FROM im_risk_profile
                WHERE status = 1 AND risk_score > 0
                  AND (expire_at IS NULL OR expire_at > CURRENT_TIMESTAMP)
                """;
        Map<Long, RiskProfile> users = new HashMap<>();
        Map<String, RiskProfile> devices = new HashMap<>();
        Map<String, RiskProfile> ips = new HashMap<>();
        Map<String, RiskProfile> groups = new HashMap<>();
        jdbcTemplate.query(sql, (RowCallbackHandler) rs -> {
            String type = rs.getString("subject_type");
            String key = rs.getString("subject_key");
            try {
                RiskProfile profile = new RiskProfile(rs.getInt("risk_score"), tags(rs.getArray("risk_tags")));
                switch (type) {
                    case "USER" -> users.put(Long.parseLong(key), profile);
                    case "DEVICE" -> devices.put(key, profile);
                    case "IP" -> ips.put(key, profile);
                    case "GROUP" -> groups.put(key, profile);
                    default -> log.warn("忽略无法识别的风险画像: type={} key={}", type, key);
                }
            } catch (RuntimeException exception) {
                log.warn("忽略非法风险画像: type={} key={} reason={}", type, key, exception.getMessage());
            }
        });
        return new RiskProfiles(users, devices, ips, groups);
    }

    private Map<Long, ActivePunishment[]> loadPunishments() {
        String sql = """
                SELECT id, user_id, punishment_type, action
                FROM im_risk_punishment
                WHERE status = 1 AND start_time <= CURRENT_TIMESTAMP
                  AND (expire_time IS NULL OR expire_time > CURRENT_TIMESTAMP)
                ORDER BY user_id, id
                """;
        Map<Long, List<ActivePunishment>> grouped = new HashMap<>();
        jdbcTemplate.query(sql, (RowCallbackHandler) rs -> {
            String type = rs.getString("punishment_type");
            long mask = punishmentSceneMask(type);
            if (mask == 0) {
                log.warn("忽略无法识别的处罚类型: punishmentId={} type={}", rs.getLong("id"), type);
                return;
            }
            ActivePunishment punishment = new ActivePunishment(
                    rs.getLong("id"), mask, RiskAction.valueOf(rs.getString("action")), "PUNISHMENT_" + type);
            grouped.computeIfAbsent(rs.getLong("user_id"), ignored -> new ArrayList<>()).add(punishment);
        });
        Map<Long, ActivePunishment[]> result = new HashMap<>(grouped.size());
        grouped.forEach((userId, values) -> result.put(userId, values.toArray(ActivePunishment[]::new)));
        return result;
    }

    private static List<String> tags(java.sql.Array array) throws SQLException {
        if (array == null) {
            return List.of();
        }
        return List.of((String[]) array.getArray());
    }

    private static long punishmentSceneMask(String type) {
        Set<RiskScene> scenes = switch (type) {
            case "WARN" -> EnumSet.allOf(RiskScene.class);
            case "MUTE", "LIMIT_MESSAGE", "LIMIT_STRANGER" -> Set.of(RiskScene.MESSAGE_SEND, RiskScene.CALL_START);
            case "LIMIT_FRIEND" -> Set.of(RiskScene.FRIEND_REQUEST);
            case "LIMIT_GROUP" -> Set.of(RiskScene.GROUP_CREATE, RiskScene.GROUP_INVITE);
            case "LIMIT_UPLOAD" -> Set.of(RiskScene.FILE_UPLOAD);
            case "FORCE_VERIFY" -> Set.of(RiskScene.LOGIN, RiskScene.SMS_SEND);
            case "KICK", "TEMP_BAN", "PERM_BAN" -> EnumSet.allOf(RiskScene.class);
            default -> Set.of();
        };
        long mask = 0;
        for (RiskScene scene : scenes) {
            mask |= 1L << scene.ordinal();
        }
        return mask;
    }

    private static RiskAction actionOf(short value) {
        return switch (value) {
            case 1 -> RiskAction.RECORD;
            case 2 -> RiskAction.CHALLENGE;
            case 3 -> RiskAction.THROTTLE;
            case 4 -> RiskAction.BAN;
            default -> RiskAction.REJECT;
        };
    }

    private static RiskScene sceneOf(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT).replace('.', '_').replace('-', '_');
        return switch (normalized) {
            case "SEND_MESSAGE", "MESSAGE", "MESSAGE_SEND" -> RiskScene.MESSAGE_SEND;
            case "SEND_SMS", "SMS", "SMS_SEND" -> RiskScene.SMS_SEND;
            case "ADD_FRIEND", "FRIEND", "FRIEND_REQUEST" -> RiskScene.FRIEND_REQUEST;
            case "CREATE_GROUP", "GROUP_CREATE" -> RiskScene.GROUP_CREATE;
            case "INVITE_GROUP", "GROUP_INVITE" -> RiskScene.GROUP_INVITE;
            case "UPLOAD", "FILE_UPLOAD" -> RiskScene.FILE_UPLOAD;
            case "CALL", "CALL_START" -> RiskScene.CALL_START;
            case "REPORT", "REPORT_SUBMIT" -> RiskScene.REPORT_SUBMIT;
            case "LOGIN" -> RiskScene.LOGIN;
            default -> null;
        };
    }
}
