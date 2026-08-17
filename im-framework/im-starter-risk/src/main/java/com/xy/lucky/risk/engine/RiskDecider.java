package com.xy.lucky.risk.engine;

import com.xy.lucky.rpc.api.risk.dto.RiskCheckCommand;
import com.xy.lucky.rpc.api.risk.dto.RiskDecision;

/** 进程内风控决策入口。业务闸门注入本接口，热路径直接本地评估，不发 Dubbo RPC。 */
public interface RiskDecider {

    RiskDecision decide(RiskCheckCommand command);
}
