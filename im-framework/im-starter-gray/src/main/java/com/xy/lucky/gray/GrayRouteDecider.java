package com.xy.lucky.gray;

import org.springframework.util.StringUtils;

import java.util.Locale;

/** Deterministic gray-lane decision shared by gateway adapters and tests. */
public final class GrayRouteDecider {

    private final GrayProperties properties;

    public GrayRouteDecider(GrayProperties properties) {
        this.properties = properties;
        if (properties.getPercentage() < 0 || properties.getPercentage() > 100) {
            throw new IllegalArgumentException("lucky.im.gray.percentage must be between 0 and 100");
        }
    }

    public String decide(String explicitRoute, String userId) {
        if (StringUtils.hasText(explicitRoute) && !isNegative(explicitRoute)) {
            return isAffirmative(explicitRoute) ? requireVersion() : explicitRoute.trim();
        }
        if (!StringUtils.hasText(userId)) {
            return null;
        }
        if (properties.getUserWhitelist().contains(userId)) {
            return requireVersion();
        }
        int percentage = properties.getPercentage();
        return percentage > 0 && Math.floorMod(userId.hashCode(), 100) < percentage
                ? requireVersion() : null;
    }

    private String requireVersion() {
        if (!StringUtils.hasText(properties.getVersion())) {
            throw new IllegalStateException("lucky.im.gray.version must not be blank when gray routing is enabled");
        }
        return properties.getVersion().trim();
    }

    private static boolean isNegative(String value) {
        return switch (normalize(value)) {
            case "false", "0", "no", "off" -> true;
            default -> false;
        };
    }

    private static boolean isAffirmative(String value) {
        return switch (normalize(value)) {
            case "true", "1", "yes", "on" -> true;
            default -> false;
        };
    }

    private static String normalize(String value) {
        return value.trim().toLowerCase(Locale.ROOT);
    }
}
