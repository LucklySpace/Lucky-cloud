package com.xy.lucky.risk.domain;

import com.xy.lucky.rpc.api.risk.enums.RiskAction;
import com.xy.lucky.rpc.api.risk.enums.RiskScene;

public record CompiledRateRule(
        long id,
        RiskScene scene,
        RateDimension dimension,
        int threshold,
        int windowSeconds,
        int score,
        RiskAction action
) {
}
