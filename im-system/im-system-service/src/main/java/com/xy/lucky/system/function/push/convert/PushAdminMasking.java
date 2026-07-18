package com.xy.lucky.system.function.push.convert;

public final class PushAdminMasking {
    private PushAdminMasking() {
    }

    public static String longText(String value) {
        if (value == null || value.isBlank()) return value;
        if (value.length() <= 20) return "****";
        return value.substring(0, 8) + "***" + value.substring(value.length() - 6);
    }
}
