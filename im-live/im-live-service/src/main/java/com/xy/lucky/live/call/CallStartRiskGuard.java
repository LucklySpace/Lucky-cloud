package com.xy.lucky.live.call;

import com.xy.lucky.live.util.LiveIds;
import com.xy.lucky.risk.engine.RiskDecider;
import com.xy.lucky.rpc.api.risk.dto.RiskCheckCommand;
import com.xy.lucky.rpc.api.risk.dto.RiskDecision;
import com.xy.lucky.rpc.api.risk.dto.RiskSubject;
import com.xy.lucky.rpc.api.risk.enums.RiskAction;
import com.xy.lucky.rpc.api.risk.enums.RiskScene;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 新呼叫（START）的风控闸（场景 {@link RiskScene#CALL_START}）：**进程内本地决策，零 RPC**。
 * 让 {@code CALL_START} 频控规则与 {@code LIMIT_CALL} 处罚在通话主链路真正生效；命中处置时返回拒绝原因，
 * 由 {@link CallSignalRouter} 以 {@code CODE_REJECTED} 回推 SEND_FAILED 给主叫。通话发起是热路径，
 * 决策器异常一律放行，绝不因旁路故障挡住正常通话。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CallStartRiskGuard {

    private static final long LOG_INTERVAL_NANOS = TimeUnit.SECONDS.toNanos(30);
    private static final String REJECT_MESSAGE = "通话发起过于频繁，请稍后重试";

    private final RiskDecider riskDecider;
    private final AtomicLong nextLogAt = new AtomicLong();

    public String rejectReason(String callerId, String calleeId, String mediaType) {
        Long userId = LiveIds.parseLongOrNull(callerId);
        if (userId == null) {
            return null;
        }
        RiskDecision decision;
        try {
            RiskSubject subject = new RiskSubject(userId, null, null, null, calleeId);
            decision = riskDecider.decide(new RiskCheckCommand(
                    UUID.randomUUID().toString(), RiskScene.CALL_START, subject,
                    System.currentTimeMillis(), attributes(mediaType)));
        } catch (RuntimeException exception) {
            logFailure(exception);
            return null;
        }
        return requiresInterception(decision.action()) ? REJECT_MESSAGE : null;
    }

    private static Map<String, String> attributes(String mediaType) {
        return StringUtils.hasText(mediaType) ? Map.of("mediaType", mediaType) : Map.of();
    }

    private void logFailure(RuntimeException exception) {
        long now = System.nanoTime();
        long next = nextLogAt.get();
        if (now >= next && nextLogAt.compareAndSet(next, now + LOG_INTERVAL_NANOS)) {
            log.warn("风控本地决策异常，通话发起链路放行: {}", exception.getMessage());
        }
    }

    private static boolean requiresInterception(RiskAction action) {
        return action == RiskAction.CHALLENGE
                || action == RiskAction.REVIEW
                || action == RiskAction.THROTTLE
                || action == RiskAction.REJECT
                || action == RiskAction.BAN;
    }
}
