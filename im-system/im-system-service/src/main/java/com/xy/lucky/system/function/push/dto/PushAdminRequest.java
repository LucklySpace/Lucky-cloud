package com.xy.lucky.system.function.push.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.List;

public final class PushAdminRequest {
    private PushAdminRequest() {
    }

    @Schema(description = "设备状态变更")
    public record DeviceStatus(
            @NotNull @Schema(description = "设备记录ID") Long id,
            @NotNull @Schema(description = "状态：1启用 0禁用 -1失效") Short status,
            @Schema(description = "原因") String reason
    ) {
    }

    @Schema(description = "设备失效")
    public record DeviceInvalidate(
            @NotNull @Schema(description = "设备记录ID") Long id,
            @Schema(description = "失效原因") String reason
    ) {
    }

    @Schema(description = "推送任务操作")
    public record TaskAction(
            @NotNull @Schema(description = "任务记录ID") Long id,
            @Schema(description = "操作原因") String reason
    ) {
    }

    @Schema(description = "保存推送模板")
    public record SaveTemplate(
            @Schema(description = "模板ID") Long id,
            @NotBlank @Schema(description = "模板编码") String templateCode,
            @NotBlank @Schema(description = "分类") String category,
            @NotBlank @Schema(description = "语言区域") String locale,
            @NotBlank @Schema(description = "标题模板") String titleTemplate,
            @NotBlank @Schema(description = "正文模板") String bodyTemplate,
            @Schema(description = "是否隐藏预览") Boolean previewSensitive,
            @Schema(description = "状态：1启用 0停用") Short status
    ) {
    }

    @Schema(description = "模板状态变更")
    public record TemplateStatus(
            @NotNull @Schema(description = "模板ID") Long id,
            @NotNull @Schema(description = "状态：1启用 0停用") Short status
    ) {
    }

    @Schema(description = "保存用户推送偏好")
    public record SavePreference(
            @Schema(description = "偏好ID") Long id,
            @NotBlank @Schema(description = "用户ID") String userId,
            @Schema(description = "应用编码") String appCode,
            @Schema(description = "是否启用推送") Boolean enabled,
            @Schema(description = "是否显示消息预览") Boolean showPreview,
            @Schema(description = "免打扰开始，HH:mm") String quietStart,
            @Schema(description = "免打扰结束，HH:mm") String quietEnd,
            @Schema(description = "时区") String timezone,
            @Schema(description = "静音会话ID列表，JSON数组或逗号分隔") String mutedSessionIds
    ) {
    }

    @Schema(description = "批量删除推送记录请求")
    public record BatchDelete(
            @NotEmpty
            @Size(max = 500)
            @Schema(description = "记录 ID 列表，单次最多 500 条")
            List<@NotNull @Positive Long> ids
    ) {
    }
}
