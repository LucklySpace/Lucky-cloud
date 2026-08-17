package com.xy.lucky.system.function.risk.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "风控运营总览")
public record RiskDashboardVo(
        long decisionTotal,
        long interceptedTotal,
        double interceptionRate,
        long pendingCaseTotal,
        long pendingAppealTotal,
        long decisionP95Micros,
        List<TrendPoint> trend,
        List<SceneDistribution> scenes,
        LocalDateTime generatedAt
) {
    public record TrendPoint(LocalDateTime bucket, long allowed, long reviewed, long rejected) {
    }

    public record SceneDistribution(String scene, long total, long intercepted) {
    }
}
