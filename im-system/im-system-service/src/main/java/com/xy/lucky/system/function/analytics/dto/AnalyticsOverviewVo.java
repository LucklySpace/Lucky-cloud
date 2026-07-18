package com.xy.lucky.system.function.analytics.dto;

public record AnalyticsOverviewVo(
        long dau,
        long messageTotal,
        long groupGrowth,
        long activeGroups,
        long fileUploads
) {
}
