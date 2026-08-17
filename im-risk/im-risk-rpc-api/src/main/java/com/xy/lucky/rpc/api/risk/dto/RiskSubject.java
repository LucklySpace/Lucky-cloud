package com.xy.lucky.rpc.api.risk.dto;

import jakarta.validation.constraints.Size;

import java.io.Serializable;

public record RiskSubject(
        Long userId,
        @Size(max = 256) String account,
        @Size(max = 128) String deviceId,
        @Size(max = 64) String ip,
        @Size(max = 128) String targetId
) implements Serializable {
}
