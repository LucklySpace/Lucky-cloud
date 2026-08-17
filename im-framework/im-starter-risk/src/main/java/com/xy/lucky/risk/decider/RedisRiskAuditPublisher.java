package com.xy.lucky.risk.decider;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xy.lucky.risk.config.RiskProperties;
import com.xy.lucky.risk.engine.RiskDecisionListener;
import com.xy.lucky.rpc.api.risk.dto.RiskCheckCommand;
import com.xy.lucky.rpc.api.risk.dto.RiskDecision;
import com.xy.lucky.rpc.api.risk.dto.RiskSubject;
import com.xy.lucky.rpc.api.risk.enums.RiskAction;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 本地决策审计发布器：把命中的决策（含按配置采样的 ALLOW）推入 Redis 列表，由 im-risk 批量落库。
 * 审计写入不落业务模块热路径；列表带上限截断，消费端故障时丢旧不丢新、绝不阻塞决策。
 */
@Slf4j
public class RedisRiskAuditPublisher implements RiskDecisionListener {

    /** 与 im-risk 消费端一致的待落库审计列表键。 */
    public static final String AUDIT_LIST_KEY = "im:risk:audit:pending";
    private static final long MAX_PENDING = 100_000L;

    private final StringRedisTemplate redisTemplate;
    private final RiskProperties properties;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public RedisRiskAuditPublisher(StringRedisTemplate redisTemplate, RiskProperties properties) {
        this.redisTemplate = redisTemplate;
        this.properties = properties;
    }

    @Override
    public void onDecision(RiskCheckCommand command, RiskDecision decision) {
        if (!shouldAudit(decision)) {
            return;
        }
        try {
            RiskSubject subject = command.subject();
            Map<String, Object> event = new LinkedHashMap<>(14);
            event.put("eventId", command.eventId());
            event.put("scene", command.scene().name());
            event.put("userId", subject.userId());
            event.put("deviceId", subject.deviceId());
            event.put("ip", subject.ip());
            event.put("targetId", subject.targetId());
            event.put("action", decision.action().name());
            event.put("riskLevel", decision.level().name());
            event.put("score", decision.score());
            event.put("reasonCode", decision.reasonCode());
            event.put("riskTags", decision.riskTags());
            event.put("matchedRuleIds", decision.matchedRuleIds());
            event.put("decisionMicros", decision.elapsedMicros());
            event.put("createdAt", System.currentTimeMillis());
            String payload = objectMapper.writeValueAsString(event);
            redisTemplate.opsForList().leftPush(AUDIT_LIST_KEY, payload);
            redisTemplate.opsForList().trim(AUDIT_LIST_KEY, 0, MAX_PENDING - 1);
        } catch (Exception exception) {
            // 审计尽力而为：发布失败绝不影响决策放行/拦截
            log.debug("发布风控审计事件失败: reason={}", exception.getMessage());
        }
    }

    private boolean shouldAudit(RiskDecision decision) {
        return decision.action() != RiskAction.ALLOW
                || ThreadLocalRandom.current().nextInt(10_000) < properties.allowAuditSampleBasisPoints();
    }
}
