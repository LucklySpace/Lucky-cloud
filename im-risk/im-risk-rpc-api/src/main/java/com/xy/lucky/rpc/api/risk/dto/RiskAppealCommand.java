package com.xy.lucky.rpc.api.risk.dto;

import java.io.Serializable;

public record RiskAppealCommand(
        String requestId,
        Long punishmentId,
        Long appellantId,
        String reason
) implements Serializable {
}
