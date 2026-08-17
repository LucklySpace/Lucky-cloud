package com.xy.lucky.risk.audit;

import com.xy.lucky.rpc.api.risk.dto.RiskCheckCommand;
import com.xy.lucky.rpc.api.risk.dto.RiskDecision;

public record RiskAuditEvent(RiskCheckCommand command, RiskDecision decision, long createdAtEpochMillis) {
}
