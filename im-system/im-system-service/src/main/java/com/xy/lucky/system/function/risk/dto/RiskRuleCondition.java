package com.xy.lucky.system.function.risk.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RiskRuleCondition(
        @NotBlank @Size(max = 64) String feature,
        @NotBlank @Pattern(regexp = "EXISTS|EQ|NE|GT|GTE|LT|LTE|CONTAINS") String operator,
        @Size(max = 256) String value
) {
}
