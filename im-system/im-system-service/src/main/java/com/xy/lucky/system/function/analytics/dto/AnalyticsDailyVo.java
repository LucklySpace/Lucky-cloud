package com.xy.lucky.system.function.analytics.dto;

import java.time.LocalDate;

public record AnalyticsDailyVo(
        LocalDate statDate,
        long dau,
        long privateMessages,
        long groupMessages,
        long totalMessages,
        long groupGrowth
) {
}
