package com.xy.lucky.rpc.api.risk.dto;

import com.xy.lucky.rpc.api.risk.enums.ReportReason;
import com.xy.lucky.rpc.api.risk.enums.ReportTargetType;

import java.io.Serializable;

public record RiskReportCommand(
        String requestId,
        Long reporterId,
        ReportTargetType targetType,
        String targetId,
        ReportReason reason,
        String description
) implements Serializable {
}
