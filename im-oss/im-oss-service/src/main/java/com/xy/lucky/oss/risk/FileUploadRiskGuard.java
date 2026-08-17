package com.xy.lucky.oss.risk;

import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.oss.exception.FileException;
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

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 文件上传受理入口的风控闸门（场景 {@link RiskScene#FILE_UPLOAD}）：**进程内本地决策，零 RPC**。
 * 让 {@code FILE_UPLOAD} 频控规则与 {@code LIMIT_UPLOAD} 处罚在上传主链路真正生效；上传是热路径，
 * 决策器异常一律放行，绝不把旁路故障放大为上传主链路故障。系统/内部上传（属主非数值 id）直接放行。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class FileUploadRiskGuard {

    private static final long LOG_INTERVAL_NANOS = TimeUnit.SECONDS.toNanos(30);

    private final RiskDecider riskDecider;
    private final AtomicLong nextLogAt = new AtomicLong();

    public void check(String ownerId, String contentType, Long fileSize) {
        Long userId = parseUserId(ownerId);
        if (userId == null) {
            return;
        }
        RiskDecision decision;
        try {
            RiskSubject subject = new RiskSubject(userId, null, null, null, null);
            decision = riskDecider.decide(new RiskCheckCommand(
                    UUID.randomUUID().toString(), RiskScene.FILE_UPLOAD, subject,
                    System.currentTimeMillis(), attributes(contentType, fileSize)));
        } catch (RuntimeException exception) {
            logFailure(exception);
            return;
        }
        if (requiresInterception(decision.action())) {
            throw new FileException(ResultCode.TOO_MANY_REQUESTS, "文件上传已被风控策略拦截，请稍后重试");
        }
    }

    private static Map<String, String> attributes(String contentType, Long fileSize) {
        Map<String, String> attributes = new HashMap<>(2);
        if (StringUtils.hasText(contentType)) {
            attributes.put("contentType", contentType);
        }
        if (fileSize != null && fileSize > 0) {
            attributes.put("fileSize", String.valueOf(fileSize));
        }
        return attributes;
    }

    private static Long parseUserId(String ownerId) {
        if (!StringUtils.hasText(ownerId)) {
            return null;
        }
        try {
            return Long.parseLong(ownerId.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private void logFailure(RuntimeException exception) {
        long now = System.nanoTime();
        long next = nextLogAt.get();
        if (now >= next && nextLogAt.compareAndSet(next, now + LOG_INTERVAL_NANOS)) {
            log.warn("风控本地决策异常，文件上传链路放行: {}", exception.getMessage());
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
