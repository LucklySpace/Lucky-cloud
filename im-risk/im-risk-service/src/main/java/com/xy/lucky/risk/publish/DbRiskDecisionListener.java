package com.xy.lucky.risk.publish;

import com.xy.lucky.risk.audit.RiskAuditSink;
import com.xy.lucky.risk.engine.RiskDecisionListener;
import com.xy.lucky.risk.signal.RiskAssociationSink;
import com.xy.lucky.rpc.api.risk.dto.RiskCheckCommand;
import com.xy.lucky.rpc.api.risk.dto.RiskDecision;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * im-risk 服务侧的决策监听：直接落库审计 + 固化关系信号（不经 Redis），覆盖 im-starter-risk 的默认
 * Redis 发布实现（@ConditionalOnMissingBean 让位于本 Bean）。业务模块侧仍走 Redis 发布 → 本服务消费落库。
 */
@Component
@RequiredArgsConstructor
public class DbRiskDecisionListener implements RiskDecisionListener {

    private final RiskAuditSink auditSink;
    private final RiskAssociationSink associationSink;

    @Override
    public void onDecision(RiskCheckCommand command, RiskDecision decision) {
        auditSink.publish(command, decision);
        associationSink.publish(command);
    }
}
