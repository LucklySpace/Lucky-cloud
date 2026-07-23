package com.xy.lucky.system.function.dashboard.dto;

/**
 * 后台概览统计：业务规模、运营待办、治理风险与基础设施状态。
 * <p>字段命名与前端 dashboard 指标一一对应。
 */
public record DashboardOverviewVo(
        long totalUsers,
        long totalGroups,
        long todayDau,
        long privateMessages,
        long groupMessages,
        long totalMessages,
        long todayPrivateMessages,
        long todayGroupMessages,
        long todayMessages,
        long sessions,
        long ossFiles,
        long todayUploads,
        long storageBytes,
        long stickers,
        long systemNotices,
        long pendingFriendRequests,
        long pendingGroupRequests,
        long pendingReviews,
        long highRiskReviews,
        long activeUserBans,
        long riskRules,
        long pushPendingTasks,
        long pushFailedTasks,
        long pushTodaySent,
        long pushTodayFailed,
        long releaseApps,
        long publishedReleases,
        long releaseAssets,
        long i18nLocales,
        long i18nNamespaces,
        long i18nPendingReviews,
        long leafSegments,
        int serviceCount,
        int serviceInstances,
        int connectNodes,
        int liveConnections
) {
}
