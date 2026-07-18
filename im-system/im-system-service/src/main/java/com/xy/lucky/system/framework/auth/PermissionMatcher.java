package com.xy.lucky.system.framework.auth;

import java.util.Collection;

public final class PermissionMatcher {

    private PermissionMatcher() {
    }

    public static boolean hasPermission(Collection<String> granted, String required) {
        if (required == null || required.isBlank()) {
            return true;
        }
        if (granted == null || granted.isEmpty()) {
            return false;
        }
        for (String entry : granted) {
            if (entry == null || entry.isBlank()) {
                continue;
            }
            if (entry.equals(required) || entry.equals("*")) {
                return true;
            }
            if (entry.endsWith(":*") && required.startsWith(entry.substring(0, entry.length() - 1))) {
                return true;
            }
        }
        return false;
    }
}
