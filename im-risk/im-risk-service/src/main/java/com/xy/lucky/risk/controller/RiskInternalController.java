package com.xy.lucky.risk.controller;

import com.xy.lucky.risk.engine.RiskDecider;
import com.xy.lucky.risk.engine.RuleSnapshotManager;
import com.xy.lucky.rpc.api.risk.dto.RiskCheckCommand;
import com.xy.lucky.rpc.api.risk.dto.RiskDecision;
import com.xy.lucky.rpc.api.risk.dto.RiskSnapshotView;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/{version}/internal/risk")
public class RiskInternalController {

    private final RiskDecider decider;
    private final RuleSnapshotManager snapshotManager;

    public RiskInternalController(RiskDecider decider, RuleSnapshotManager snapshotManager) {
        this.decider = decider;
        this.snapshotManager = snapshotManager;
    }

    @PostMapping("/check")
    public RiskDecision check(@Valid @RequestBody RiskCheckCommand command) {
        return decider.decide(command);
    }

    @GetMapping("/snapshot")
    public RiskSnapshotView snapshot() {
        return snapshotManager.current().view();
    }
}
