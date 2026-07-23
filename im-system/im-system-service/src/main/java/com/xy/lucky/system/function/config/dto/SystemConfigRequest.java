package com.xy.lucky.system.function.config.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

public final class SystemConfigRequest {
    private SystemConfigRequest() {
    }

    public record Save(
            Long id,
            @NotBlank @Size(max = 128) String configKey,
            @NotBlank @Size(max = 128) String configName,
            @NotBlank @Size(max = 64) String category,
            @Size(max = 32) String scope,
            @Min(0) @Max(1) Integer clientVisible,
            @NotBlank @Size(max = 32) String valueType,
            String configValue,
            String defaultValue,
            String options,
            @Min(0) @Max(1) Integer status,
            @Min(0) @Max(1) Integer builtIn,
            @Size(max = 500) String description
    ) {
    }

    public record Status(
            @NotNull @Min(0) @Max(1) Integer status
    ) {
    }

    public record Keys(
            @NotEmpty List<@NotBlank String> keys
    ) {
    }
}
