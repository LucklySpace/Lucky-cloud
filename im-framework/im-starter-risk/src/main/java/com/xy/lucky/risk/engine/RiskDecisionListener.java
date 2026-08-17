package com.xy.lucky.risk.engine;

import com.xy.lucky.rpc.api.risk.dto.RiskCheckCommand;
import com.xy.lucky.rpc.api.risk.dto.RiskDecision;

/**
 * 决策后置回调。默认实现把命中的决策异步发布到 Redis，由 im-risk 落库审计与聚合关系信号，
 * 从而把审计写入从业务热路径剥离。可被替换（如 im-risk 服务侧直接落库）。
 */
@FunctionalInterface
public interface RiskDecisionListener {

    void onDecision(RiskCheckCommand command, RiskDecision decision);

    RiskDecisionListener NOOP = (command, decision) -> {
    };
}
