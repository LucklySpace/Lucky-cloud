package com.xy.lucky.risk.domain;

import com.xy.lucky.rpc.api.risk.enums.RiskAction;
import com.xy.lucky.rpc.api.risk.enums.RiskScene;

import java.util.List;
import java.util.Map;
import java.util.Arrays;
import java.util.Objects;

public record CompiledFeatureRule(
        long id,
        String code,
        RiskScene scene,
        FeatureCondition[] conditions,
        int score,
        RiskAction action,
        List<String> tags
) {
    public CompiledFeatureRule {
        conditions = conditions.clone();
        tags = List.copyOf(tags);
    }

    public boolean matches(Map<String, String> features) {
        if (conditions.length == 0) {
            return false;
        }
        for (FeatureCondition condition : conditions) {
            if (!condition.matches(features)) {
                return false;
            }
        }
        return true;
    }

    @Override
    public FeatureCondition[] conditions() {
        return conditions.clone();
    }

    @Override
    public boolean equals(Object object) {
        if (this == object) {
            return true;
        }
        if (!(object instanceof CompiledFeatureRule other)) {
            return false;
        }
        return id == other.id && score == other.score && Objects.equals(code, other.code)
                && scene == other.scene && Arrays.equals(conditions, other.conditions)
                && action == other.action && Objects.equals(tags, other.tags);
    }

    @Override
    public int hashCode() {
        int result = Objects.hash(id, code, scene, score, action, tags);
        return 31 * result + Arrays.hashCode(conditions);
    }
}
