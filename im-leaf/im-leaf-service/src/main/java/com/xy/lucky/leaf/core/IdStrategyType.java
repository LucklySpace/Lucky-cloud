package com.xy.lucky.leaf.core;

import java.util.Arrays;
import java.util.stream.Collectors;

/**
 * ID 生成策略类型，与 REST / Dubbo API 的 {@code type} 参数一一对应。
 */
public enum IdStrategyType {

    SNOWFLAKE("snowflake"),
    REDIS_SEGMENT("redis"),
    UID("uid"),
    UUID("uuid");

    private final String code;

    IdStrategyType(String code) {
        this.code = code;
    }

    public String getCode() {
        return code;
    }

    public static IdStrategyType fromCode(String code) {
        if (code == null || code.isBlank()) {
            throw new IllegalArgumentException("Strategy type must not be blank");
        }
        String normalized = code.trim();
        for (IdStrategyType type : values()) {
            if (type.code.equalsIgnoreCase(normalized)) {
                return type;
            }
        }
        throw new IllegalArgumentException(
                "Unsupported strategy type: " + code + ". Supported: "
                        + Arrays.stream(values()).map(IdStrategyType::getCode).collect(Collectors.joining(", ")));
    }
}
