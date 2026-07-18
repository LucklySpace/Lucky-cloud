package com.xy.lucky.system.function.security.convert;

final class SecurityAdminMasking {
    private SecurityAdminMasking() {
    }

    static String ip(String value) {
        if (value == null || value.isBlank()) return value;
        int lastDot = value.lastIndexOf('.');
        if (lastDot > 0) return value.substring(0, lastDot + 1) + "*";
        int lastColon = value.lastIndexOf(':');
        return lastColon > 0 ? value.substring(0, lastColon + 1) + "*" : "***";
    }

    static String longText(String value) {
        if (value == null || value.length() <= 24) return value;
        return value.substring(0, 12) + "***" + value.substring(value.length() - 8);
    }
}
