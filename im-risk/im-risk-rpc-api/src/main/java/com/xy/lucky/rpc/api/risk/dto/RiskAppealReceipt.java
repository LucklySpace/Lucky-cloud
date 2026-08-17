package com.xy.lucky.rpc.api.risk.dto;

import java.io.Serializable;

public record RiskAppealReceipt(Long appealId, String status) implements Serializable {
}
