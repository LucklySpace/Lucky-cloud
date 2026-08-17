package com.xy.lucky.risk.rpc;

import com.xy.lucky.risk.engine.RiskDecider;
import com.xy.lucky.risk.engine.RuleSnapshotManager;
import com.xy.lucky.rpc.api.risk.RiskRpcService;
import com.xy.lucky.rpc.api.risk.dto.RiskCheckCommand;
import com.xy.lucky.rpc.api.risk.dto.RiskDecision;
import com.xy.lucky.rpc.api.risk.dto.RiskSnapshotView;
import org.apache.dubbo.config.annotation.DubboService;

@DubboService(interfaceClass = RiskRpcService.class, timeout = 50, retries = 0)
public class RiskRpcServiceImpl implements RiskRpcService {

    private final RiskDecider decider;
    private final RuleSnapshotManager snapshotManager;

    public RiskRpcServiceImpl(RiskDecider decider, RuleSnapshotManager snapshotManager) {
        this.decider = decider;
        this.snapshotManager = snapshotManager;
    }

    @Override
    public RiskDecision check(RiskCheckCommand command) {
        return decider.decide(command);
    }

    @Override
    public RiskSnapshotView snapshot() {
        return snapshotManager.current().view();
    }

    @Override
    public RiskSnapshotView reload() {
        return snapshotManager.reload();
    }
}
