package com.xy.lucky.rpc.api.risk.dto;

import com.xy.lucky.rpc.api.risk.enums.RiskScene;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.io.Serializable;
import java.util.Map;

public record RiskCheckCommand(
        @NotBlank @Size(max = 64) String eventId,
        @NotNull RiskScene scene,
        @NotNull RiskSubject subject,
        long occurredAtEpochMillis,
        Map<String, String> attributes
) implements Serializable {

    public RiskCheckCommand {
        attributes = attributes == null ? Map.of() : Map.copyOf(attributes);
    }
}
