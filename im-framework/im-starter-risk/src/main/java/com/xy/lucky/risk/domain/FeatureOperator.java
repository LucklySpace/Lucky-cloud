package com.xy.lucky.risk.domain;

import java.util.Locale;

public enum FeatureOperator {
    EXISTS,
    EQ,
    NE,
    GT,
    GTE,
    LT,
    LTE,
    CONTAINS;

    public static FeatureOperator parse(String value) {
        return valueOf(value.trim().toUpperCase(Locale.ROOT));
    }

    public boolean matches(String actual, String expected) {
        if (this == EXISTS) {
            return actual != null && !actual.isBlank();
        }
        if (actual == null) {
            return false;
        }
        return switch (this) {
            case EQ -> expected != null && actual.equalsIgnoreCase(expected);
            case NE -> expected != null && !actual.equalsIgnoreCase(expected);
            case CONTAINS -> expected != null && actual.contains(expected);
            case GT -> number(actual) > number(expected);
            case GTE -> number(actual) >= number(expected);
            case LT -> number(actual) < number(expected);
            case LTE -> number(actual) <= number(expected);
            case EXISTS -> true;
        };
    }

    private static double number(String value) {
        try {
            return Double.parseDouble(value);
        } catch (NumberFormatException exception) {
            return Double.NaN;
        }
    }
}
