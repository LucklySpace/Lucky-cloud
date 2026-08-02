package com.xy.lucky.rpc.api.logging.enums;

import com.fasterxml.jackson.annotation.JsonCreator;

/**
 * 日志级别枚举
 */
public enum LogLevel {
    TRACE,
    DEBUG,
    INFO,
    WARN,
    ERROR;

    @JsonCreator
    public static LogLevel from(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return LogLevel.valueOf(value.trim().toUpperCase());
    }
}
