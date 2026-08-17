package com.xy.lucky.risk.signal;

import com.xy.lucky.rpc.api.risk.dto.RiskSubject;
import com.xy.lucky.rpc.api.risk.enums.RiskScene;

public record RiskAssociationEvent(RiskScene scene, RiskSubject subject, long occurredAtEpochMillis) {
}
