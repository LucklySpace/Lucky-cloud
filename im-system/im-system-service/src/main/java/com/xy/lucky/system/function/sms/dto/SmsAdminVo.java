package com.xy.lucky.system.function.sms.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 短信管理后台返回视图。
 */
public final class SmsAdminVo {

    private SmsAdminVo() {
    }

    /** 发送记录行（不含 phone_hash，不泄露可反查信息）。 */
    @Schema(description = "短信发送记录")
    public record Record(
            Long id,
            String taskId,
            String phoneMasked,
            String countryCode,
            String scene,
            String lane,
            String channel,
            String status,
            Integer attempts,
            String errorCode,
            String errorMsg,
            String clientIp,
            String deviceId,
            LocalDateTime acceptedAt,
            LocalDateTime sentAt,
            LocalDateTime createTime
    ) {
    }

    /** 统计概览（时间范围内）。 */
    @Schema(description = "短信统计概览")
    public record Overview(
            long total,
            long sent,
            long failed,
            long dead,
            long expired,
            long pending,
            @Schema(description = "成功率（sent / total，保留两位小数）") double successRate
    ) {
    }

    /** 渠道维度分布。 */
    @Schema(description = "渠道分布")
    public record ChannelStat(String channel, long total, long sent, double successRate) {
    }

    /** 错误码 Top。 */
    @Schema(description = "错误码统计")
    public record ErrorStat(String errorCode, long count) {
    }

    /** 日发送趋势点。 */
    @Schema(description = "日趋势")
    public record TrendPoint(String date, long total, long sent) {
    }

    /** 统计看板聚合。 */
    @Schema(description = "短信统计看板")
    public record Dashboard(
            Overview overview,
            List<ChannelStat> channels,
            List<ErrorStat> topErrors,
            List<TrendPoint> trend
    ) {
    }
}
