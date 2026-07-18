package com.xy.lucky.rpc.api.push.enums;

public enum PushChannel {
    APNS,
    APNS_VOIP,
    FCM,
    HUAWEI,
    XIAOMI,
    OPPO,
    VIVO,
    HONOR,
    MEIZU,
    WEB_PUSH,
    INTERNAL;

    public static PushChannel of(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return PushChannel.valueOf(value.trim().toUpperCase().replace("-", "_"));
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }
}
