package com.xy.lucky.risk.engine;

import com.xy.lucky.risk.domain.RuleSnapshot;

/**
 * 规则快照来源。业务模块侧默认实现读 Redis 发布的快照；im-risk 服务侧可用本地 DB 快照覆盖，
 * 使同一引擎既服务在线业务的本地决策，也服务管理端模拟/内部校验。
 */
public interface RiskSnapshotSource {

    RuleSnapshot current();
}
