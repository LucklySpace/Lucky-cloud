package com.xy.lucky.business.risk;

import com.xy.lucky.general.exception.GlobalException;
import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.risk.engine.RiskDecider;
import com.xy.lucky.rpc.api.risk.dto.RiskCheckCommand;
import com.xy.lucky.rpc.api.risk.dto.RiskDecision;
import com.xy.lucky.rpc.api.risk.dto.RiskSubject;
import com.xy.lucky.rpc.api.risk.enums.RiskAction;
import com.xy.lucky.rpc.api.risk.enums.RiskScene;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/** 好友与群组高风险写入的统一准入闸门：**进程内本地决策，零 RPC**；决策器异常时放行，不放大为业务链路故障。 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BusinessRiskGuard {

    private static final long LOG_INTERVAL_NANOS = TimeUnit.SECONDS.toNanos(30);

    private final RiskDecider riskDecider;
    private final AtomicLong nextLogAt = new AtomicLong();

    public void check(RiskScene scene, Long userId, String targetId, Map<String, String> attributes) {
        RiskDecision decision;
        try {
            RiskSubject subject = new RiskSubject(userId, null, null, null, targetId);
            decision = riskDecider.decide(new RiskCheckCommand(
                    UUID.randomUUID().toString(), scene, subject, System.currentTimeMillis(), attributes));
        } catch (RuntimeException exception) {
            logFailure(exception);
            return;
        }
        if (requiresInterception(decision.action())) {
            throw new GlobalException(ResultCode.TOO_MANY_REQUESTS, "操作已被风控策略拦截，请稍后重试");
        }
    }

    private void logFailure(RuntimeException exception) {
        long now = System.nanoTime();
        long next = nextLogAt.get();
        if (now >= next && nextLogAt.compareAndSet(next, now + LOG_INTERVAL_NANOS)) {
            log.warn("风控本地决策异常，业务写链路放行: {}", exception.getMessage());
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
