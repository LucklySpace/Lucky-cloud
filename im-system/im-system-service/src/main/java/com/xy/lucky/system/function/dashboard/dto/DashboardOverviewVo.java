package com.xy.lucky.system.function.dashboard.dto;

/**
 * 后台概览统计：各业务实体总量，用于首页指标卡。
 * <p>均为 {@code COUNT(*)} 全表计数，字段命名与前端 dashboard 指标一一对应。
 */
public record DashboardOverviewVo(
        long totalUsers,
        long totalGroups,
        long privateMessages,
        long groupMessages,
        long totalMessages,
        long sessions,
        long ossFiles,
        long stickers,
        long systemNotices,
        long leafSegments,
        int serviceCount,
        int serviceInstances,
        int connectNodes,
        int liveConnections
) {
}
