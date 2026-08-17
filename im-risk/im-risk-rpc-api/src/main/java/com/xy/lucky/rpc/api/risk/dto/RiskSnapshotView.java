package com.xy.lucky.rpc.api.risk.dto;

import java.io.Serializable;

public record RiskSnapshotView(
        long version,
        long loadedAtEpochMillis,
        int rateRuleCount,
        int featureRuleCount,
        int ipRuleCount,
        int profileCount,
        int punishmentCount
) implements Serializable {
}
