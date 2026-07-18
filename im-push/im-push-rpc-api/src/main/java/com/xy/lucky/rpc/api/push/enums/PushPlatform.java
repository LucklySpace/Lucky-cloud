package com.xy.lucky.rpc.api.push.enums;

public enum PushPlatform {
    IOS,
    ANDROID,
    HARMONY,
    DESKTOP,
    WEB,
    UNKNOWN;

    public static PushPlatform of(String value) {
        if (value == null || value.isBlank()) {
            return UNKNOWN;
        }
        try {
            return PushPlatform.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException ignored) {
            return UNKNOWN;
        }
    }
}
