package com.xy.lucky.auth.risk;

import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.risk.engine.RiskDecider;
import com.xy.lucky.rpc.api.risk.dto.RiskCheckCommand;
import com.xy.lucky.rpc.api.risk.dto.RiskDecision;
import com.xy.lucky.rpc.api.risk.dto.RiskSubject;
import com.xy.lucky.rpc.api.risk.enums.RiskAction;
import com.xy.lucky.rpc.api.risk.enums.RiskLevel;
import com.xy.lucky.rpc.api.risk.enums.RiskScene;
import com.xy.lucky.security.exception.AuthenticationFailException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 认证入口风控闸门：**进程内本地决策，零 RPC**。规则快照由 im-starter-risk 从 Redis 加载并本地缓存；
 * 决策器异常时降级为记录放行，由本地频控继续托底（登录场景计数不可用时引擎内部按 fail-closed 挑战）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AuthRiskGuard {

    private static final long LOG_INTERVAL_NANOS = TimeUnit.SECONDS.toNanos(30);
    private static final RiskDecision DEGRADED = new RiskDecision(
            RiskAction.RECORD, RiskLevel.LOW, RiskAction.RECORD.severity(), "RISK_SERVICE_DEGRADED",
            List.of("RISK_SERVICE_DEGRADED"), 0, List.of(), 0, 0);

    private final RiskDecider riskDecider;
    private final AtomicLong nextLogAt = new AtomicLong();

    public RiskDecision checkLogin(Long userId, String account, String deviceId, String clientIp, String authType) {
        return check(RiskScene.LOGIN, userId, account, deviceId, clientIp, null, Map.of("authType", safe(authType)));
    }

    public void checkSms(String phone, String deviceId, String clientIp) {
        RiskDecision decision = check(RiskScene.SMS_SEND, null, phone, deviceId, clientIp, null, Map.of());
        if (requiresInterception(decision.action())) {
            throw new AuthenticationFailException(ResultCode.AUTH_RATE_LIMITED);
        }
    }

    public boolean requiresChallenge(RiskDecision decision) {
        return decision.action() == RiskAction.CHALLENGE || decision.action() == RiskAction.REVIEW;
    }

    public void assertLoginAllowed(RiskDecision decision) {
        if (decision.action() == RiskAction.THROTTLE
                || decision.action() == RiskAction.REJECT
                || decision.action() == RiskAction.BAN) {
            throw new AuthenticationFailException(ResultCode.AUTH_RATE_LIMITED);
        }
    }

    private RiskDecision check(RiskScene scene, Long userId, String account, String deviceId,
                               String clientIp, String targetId, Map<String, String> attributes) {
        try {
            RiskSubject subject = new RiskSubject(userId, account, deviceId, clientIp, targetId);
            return riskDecider.decide(new RiskCheckCommand(
                    UUID.randomUUID().toString(), scene, subject, System.currentTimeMillis(), attributes));
        } catch (RuntimeException exception) {
            logFailure(exception);
            return DEGRADED;
        }
    }

    private void logFailure(RuntimeException exception) {
        long now = System.nanoTime();
        long next = nextLogAt.get();
        if (now >= next && nextLogAt.compareAndSet(next, now + LOG_INTERVAL_NANOS)) {
            log.warn("风控本地决策异常，认证链路进入本地防线降级: {}", exception.getMessage());
        }
    }

    private static boolean requiresInterception(RiskAction action) {
        return action == RiskAction.CHALLENGE
                || action == RiskAction.REVIEW
                || action == RiskAction.THROTTLE
                || action == RiskAction.REJECT
                || action == RiskAction.BAN;
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }
}
