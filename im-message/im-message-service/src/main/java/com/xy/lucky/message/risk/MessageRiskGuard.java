package com.xy.lucky.message.risk;

import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.message.exception.MessageException;
import com.xy.lucky.risk.engine.RiskDecider;
import com.xy.lucky.rpc.api.risk.dto.RiskCheckCommand;
import com.xy.lucky.rpc.api.risk.dto.RiskDecision;
import com.xy.lucky.rpc.api.risk.dto.RiskSubject;
import com.xy.lucky.rpc.api.risk.enums.RiskAction;
import com.xy.lucky.rpc.api.risk.enums.RiskScene;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 消息入口风控闸门：**进程内本地决策，零 RPC**。规则快照由 im-starter-risk 从 Redis 加载并本地缓存，
 * 频控计数走本地 Redis Lua，热路径不再逐条 Dubbo 调用 im-risk。决策器异常时熔断放行，绝不把旁路
 * 故障放大为 IM 主链路故障。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MessageRiskGuard {

    private static final long LOG_INTERVAL_NANOS = TimeUnit.SECONDS.toNanos(30);

    private final RiskDecider riskDecider;
    private final AtomicLong nextLogAt = new AtomicLong();

    public void check(String eventId, Long userId, String targetId, Map<String, String> features) {
        RiskDecision decision;
        try {
            RiskSubject subject = new RiskSubject(userId, null, null, null, targetId);
            decision = riskDecider.decide(new RiskCheckCommand(
                    normalizeEventId(eventId),
                    RiskScene.MESSAGE_SEND,
                    subject,
                    System.currentTimeMillis(),
                    features));
        } catch (RuntimeException exception) {
            logFailure(exception);
            return;
        }
        if (requiresInterception(decision.action())) {
            throw new MessageException(ResultCode.TOO_MANY_REQUESTS,
                    "消息已被风控策略拦截，请稍后重试");
        }
    }

    private void logFailure(RuntimeException exception) {
        long now = System.nanoTime();
        long next = nextLogAt.get();
        if (now >= next && nextLogAt.compareAndSet(next, now + LOG_INTERVAL_NANOS)) {
            log.warn("风控本地决策异常，消息链路放行: {}", exception.getMessage());
        }
    }

    private static boolean requiresInterception(RiskAction action) {
        return action == RiskAction.CHALLENGE
                || action == RiskAction.REVIEW
                || action == RiskAction.THROTTLE
                || action == RiskAction.REJECT
                || action == RiskAction.BAN;
    }

    private static String normalizeEventId(String eventId) {
        if (eventId.length() <= 64) {
            return eventId;
        }
        return "message:" + UUID.nameUUIDFromBytes(eventId.getBytes(StandardCharsets.UTF_8));
    }
}
