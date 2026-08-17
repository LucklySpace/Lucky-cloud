package com.xy.lucky.risk.domain;

import java.util.Map;

public record FeatureCondition(String feature, FeatureOperator operator, String expected) {

    public boolean matches(Map<String, String> features) {
        return operator.matches(features.get(feature), expected);
    }
}
