package com.xy.lucky.system.function.analytics.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "IM 后台数据分析概览")
public record AnalyticsOverviewVo(
        @Schema(description = "今日活跃用户数")
        long dau,
        @Schema(description = "消息总量")
        long messageTotal,
        @Schema(description = "私聊消息总量")
        long privateMessages,
        @Schema(description = "群聊消息总量")
        long groupMessages,
        @Schema(description = "今日新增群数")
        long groupGrowth,
        @Schema(description = "正常启用群数")
        long activeGroups,
        @Schema(description = "文件上传总数")
        long fileUploads
) {
}
