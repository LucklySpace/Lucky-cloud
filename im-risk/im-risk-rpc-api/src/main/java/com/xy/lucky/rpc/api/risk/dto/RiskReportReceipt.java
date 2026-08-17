package com.xy.lucky.rpc.api.risk.dto;

import java.io.Serializable;

public record RiskReportReceipt(Long reportId, Long caseId, String status) implements Serializable {
}
