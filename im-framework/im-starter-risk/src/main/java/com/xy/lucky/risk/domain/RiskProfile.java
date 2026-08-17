package com.xy.lucky.risk.domain;

import java.util.List;

public record RiskProfile(int score, List<String> tags) {

    public RiskProfile {
        score = Math.max(0, Math.min(100, score));
        tags = tags == null ? List.of() : List.copyOf(tags);
    }
}
