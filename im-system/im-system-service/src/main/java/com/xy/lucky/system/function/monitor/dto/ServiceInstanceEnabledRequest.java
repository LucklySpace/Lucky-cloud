package com.xy.lucky.system.function.monitor.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record ServiceInstanceEnabledRequest(
        @NotBlank String service,
        @NotBlank String host,
        @Min(1) @Max(65535) int port,
        @NotNull Boolean enabled
) {
}
