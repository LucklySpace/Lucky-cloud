package com.xy.lucky.rpc.api.risk;

import com.xy.lucky.rpc.api.risk.dto.RiskCheckCommand;
import com.xy.lucky.rpc.api.risk.dto.RiskDecision;
import com.xy.lucky.rpc.api.risk.dto.RiskSnapshotView;

public interface RiskRpcService {

    RiskDecision check(RiskCheckCommand command);

    RiskSnapshotView snapshot();

    RiskSnapshotView reload();
}
