package com.xy.lucky.system.function.push.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

public final class PushAdminVo {
    public static final String DATE_TIME_PATTERN = "yyyy-MM-dd HH:mm:ss";

    private PushAdminVo() {
    }

    @Schema(description = "推送概览")
    public record Overview(
            @Schema(description = "设备总数") Long deviceTotal,
            @Schema(description = "启用设备数") Long enabledDeviceCount,
            @Schema(description = "失效设备数") Long invalidDeviceCount,
            @Schema(description = "任务总数") Long taskTotal,
            @Schema(description = "待投递任务数") Long pendingTaskCount,
            @Schema(description = "失败任务数") Long failedTaskCount,
            @Schema(description = "今日任务数") Long todayTaskCount,
            @Schema(description = "今日成功投递数") Long todaySentAttemptCount,
            @Schema(description = "今日失败投递数") Long todayFailedAttemptCount,
            @Schema(description = "模板数") Long templateCount,
            @Schema(description = "偏好数") Long preferenceCount
    ) {
    }

    @Schema(description = "推送设备")
    public record Device(
            @Schema(description = "主键") Long id,
            @Schema(description = "用户ID") String userId,
            @Schema(description = "设备ID") String deviceId,
            @Schema(description = "平台") String platform,
            @Schema(description = "通道") String channel,
            @Schema(description = "Token 脱敏") String tokenMask,
            @Schema(description = "Token Hash") String tokenHash,
            @Schema(description = "应用编码") String appCode,
            @Schema(description = "包名") String packageName,
            @Schema(description = "设备名") String deviceName,
            @Schema(description = "设备型号") String deviceModel,
            @Schema(description = "系统版本") String osVersion,
            @Schema(description = "应用版本") String appVersion,
            @Schema(description = "语言") String language,
            @Schema(description = "时区") String timezone,
            @Schema(description = "是否允许通知") Boolean notificationEnabled,
            @Schema(description = "状态：1启用 0禁用 -1失效") Short status,
            @Schema(description = "元数据") String metadata,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "最近注册时间", type = "string", example = "2026-07-16 10:20:30") LocalDateTime lastRegisterTime,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "最近活跃时间", type = "string", example = "2026-07-16 10:20:30") LocalDateTime lastActiveTime,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "失效时间", type = "string", example = "2026-07-16 10:20:30") LocalDateTime invalidTime,
            @Schema(description = "失效原因") String invalidReason,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "创建时间", type = "string", example = "2026-07-16 10:20:30") LocalDateTime createTime,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "更新时间", type = "string", example = "2026-07-16 10:20:30") LocalDateTime updateTime
    ) {
    }

    @Schema(description = "推送任务")
    public record Task(
            @Schema(description = "主键") Long id,
            @Schema(description = "任务ID") String taskId,
            @Schema(description = "消息ID") String messageId,
            @Schema(description = "Envelope Code") Integer envelopeCode,
            @Schema(description = "分类") String category,
            @Schema(description = "优先级") String priority,
            @Schema(description = "发送人ID") String senderId,
            @Schema(description = "接收人ID") String receiverId,
            @Schema(description = "会话ID") String sessionId,
            @Schema(description = "标题") String title,
            @Schema(description = "正文") String body,
            @Schema(description = "角标") Integer badge,
            @Schema(description = "静默推送") Boolean silent,
            @Schema(description = "折叠键") String collapseKey,
            @Schema(description = "TTL 秒") Integer ttlSeconds,
            @Schema(description = "数据 JSON") String dataJson,
            @Schema(description = "状态") String status,
            @Schema(description = "投递次数") Integer attemptCount,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "下次重试时间", type = "string", example = "2026-07-16 10:20:30") LocalDateTime nextRetryTime,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "发送完成时间", type = "string", example = "2026-07-16 10:20:30") LocalDateTime sentTime,
            @Schema(description = "失败原因") String failReason,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "创建时间", type = "string", example = "2026-07-16 10:20:30") LocalDateTime createTime,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "更新时间", type = "string", example = "2026-07-16 10:20:30") LocalDateTime updateTime
    ) {
    }

    @Schema(description = "单设备投递记录")
    public record Attempt(
            @Schema(description = "主键") Long id,
            @Schema(description = "任务ID") String taskId,
            @Schema(description = "设备记录ID") Long deviceId,
            @Schema(description = "用户ID") String userId,
            @Schema(description = "通道") String channel,
            @Schema(description = "平台消息ID") String providerMessageId,
            @Schema(description = "状态") String status,
            @Schema(description = "错误码") String errorCode,
            @Schema(description = "错误信息") String errorMessage,
            @Schema(description = "耗时毫秒") Long costMs,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "创建时间", type = "string", example = "2026-07-16 10:20:30") LocalDateTime createTime
    ) {
    }

    @Schema(description = "通知模板（多渠道 PUSH/SMS/EMAIL/INBOX）")
    public record Template(
            @Schema(description = "主键") Long id,
            @Schema(description = "模板编码") String templateCode,
            @Schema(description = "渠道：PUSH/SMS/EMAIL/INBOX") String channel,
            @Schema(description = "分类") String category,
            @Schema(description = "语言区域") String locale,
            @Schema(description = "标题/主题模板") String titleTemplate,
            @Schema(description = "正文模板") String bodyTemplate,
            @Schema(description = "正文类型：TEXT/HTML") String contentType,
            @Schema(description = "占位符清单（JSON 数组文本）") String variables,
            @Schema(description = "是否隐藏预览") Boolean previewSensitive,
            @Schema(description = "状态：1启用 0停用") Short status,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "创建时间", type = "string", example = "2026-07-16 10:20:30") LocalDateTime createTime,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "更新时间", type = "string", example = "2026-07-16 10:20:30") LocalDateTime updateTime
    ) {
    }

    @Schema(description = "模板批量导入结果")
    public record TemplateImportResult(
            @Schema(description = "提交总条数") int total,
            @Schema(description = "新增条数") int inserted,
            @Schema(description = "更新条数") int updated,
            @Schema(description = "跳过（非法）条数") int failed
    ) {
    }

    @Schema(description = "模板渲染预览结果")
    public record TemplateRender(
            @Schema(description = "渲染后的标题/主题") String title,
            @Schema(description = "渲染后的正文") String body,
            @Schema(description = "正文类型：TEXT/HTML") String contentType
    ) {
    }

    @Schema(description = "测试发送受理结果")
    public record TestSendResult(
            @Schema(description = "是否整体受理成功") boolean accepted,
            @Schema(description = "幂等命中（已发过跳过）") boolean duplicated,
            @Schema(description = "受理说明/失败原因") String message
    ) {
    }

    @Schema(description = "用户推送偏好")
    public record Preference(
            @Schema(description = "主键") Long id,
            @Schema(description = "用户ID") String userId,
            @Schema(description = "应用编码") String appCode,
            @Schema(description = "是否启用推送") Boolean enabled,
            @Schema(description = "是否显示消息预览") Boolean showPreview,
            @Schema(description = "免打扰开始") String quietStart,
            @Schema(description = "免打扰结束") String quietEnd,
            @Schema(description = "时区") String timezone,
            @Schema(description = "静音会话") String mutedSessionIds,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "创建时间", type = "string", example = "2026-07-16 10:20:30") LocalDateTime createTime,
            @JsonFormat(pattern = DATE_TIME_PATTERN)
            @Schema(description = "更新时间", type = "string", example = "2026-07-16 10:20:30") LocalDateTime updateTime
    ) {
    }

    @Schema(description = "推送通道安全配置摘要")
    public record Provider(
            @Schema(description = "通道") String channel,
            @Schema(description = "全局推送是否启用") Boolean globalEnabled,
            @Schema(description = "通道是否启用") Boolean enabled,
            @Schema(description = "必要配置是否完整") Boolean configured,
            @Schema(description = "是否 dry-run") Boolean dryRun,
            @Schema(description = "是否生产环境") Boolean production,
            @Schema(description = "Endpoint 是否已配置") Boolean endpointConfigured,
            @Schema(description = "AppId 是否已配置") Boolean appIdConfigured,
            @Schema(description = "AppKey 是否已配置") Boolean appKeyConfigured,
            @Schema(description = "密钥/证书是否已配置") Boolean secretConfigured,
            @Schema(description = "项目 ID 是否已配置") Boolean projectIdConfigured,
            @Schema(description = "Topic / Bundle ID") String topic,
            @Schema(description = "包名") String packageName,
            @Schema(description = "区域") String region,
            @Schema(description = "点击动作") String clickAction,
            @Schema(description = "连接超时毫秒") Integer connectTimeoutMs,
            @Schema(description = "读取超时毫秒") Integer readTimeoutMs
    ) {
    }
}
