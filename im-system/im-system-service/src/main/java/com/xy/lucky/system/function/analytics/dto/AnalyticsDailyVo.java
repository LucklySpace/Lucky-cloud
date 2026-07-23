package com.xy.lucky.system.function.analytics.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;

@Schema(description = "IM 后台运营日报")
public record AnalyticsDailyVo(
        @Schema(description = "统计日期")
        LocalDate statDate,
        @Schema(description = "日活用户数")
        long dau,
        @Schema(description = "私聊消息数")
        long privateMessages,
        @Schema(description = "群聊消息数")
        long groupMessages,
        @Schema(description = "消息总数")
        long totalMessages,
        @Schema(description = "新增群数")
        long groupGrowth
) {
}
