package com.xy.lucky.system.function.monitor.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

public record ServiceInstanceKeyRequest(
        @NotBlank String service,
        @NotBlank String host,
        @Min(1) @Max(65535) int port
) {
}
