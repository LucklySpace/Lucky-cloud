package com.xy.lucky.system.function.user.convert;

final class ImUserMasking {

    private ImUserMasking() {
    }

    static String mobile(String value) {
        if (value == null || value.length() < 7) {
            return value;
        }
        return value.substring(0, 3) + "****" + value.substring(value.length() - 4);
    }

    static String email(String value) {
        if (value == null || value.isBlank()) {
            return value;
        }
        int at = value.indexOf('@');
        if (at <= 1) {
            return "***" + (at >= 0 ? value.substring(at) : "");
        }
        return value.charAt(0) + "***" + value.substring(at);
    }

    static String ip(String value) {
        if (value == null || value.isBlank()) {
            return value;
        }
        int lastDot = value.lastIndexOf('.');
        if (lastDot > 0) {
            return value.substring(0, lastDot + 1) + "*";
        }
        int lastColon = value.lastIndexOf(':');
        return lastColon > 0 ? value.substring(0, lastColon + 1) + "*" : "***";
    }

    static String longText(String value) {
        if (value == null || value.length() <= 24) {
            return value;
        }
        return value.substring(0, 12) + "***" + value.substring(value.length() - 8);
    }
}
