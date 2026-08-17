package com.xy.lucky.rpc.api.risk.dto;

import com.xy.lucky.rpc.api.risk.enums.RiskAction;
import com.xy.lucky.rpc.api.risk.enums.RiskLevel;

import java.io.Serializable;
import java.util.List;

public record RiskDecision(
        RiskAction action,
        RiskLevel level,
        int score,
        String reasonCode,
        List<String> riskTags,
        long retryAfterMillis,
        List<Long> matchedRuleIds,
        long snapshotVersion,
        long elapsedMicros
) implements Serializable {

    public RiskDecision {
        riskTags = riskTags == null ? List.of() : List.copyOf(riskTags);
        matchedRuleIds = matchedRuleIds == null ? List.of() : List.copyOf(matchedRuleIds);
    }

    public boolean allowed() {
        return action == RiskAction.ALLOW || action == RiskAction.RECORD;
    }
}
