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

    @Schema(description = "保存通知模板")
    public record SaveTemplate(
            @Schema(description = "模板ID") Long id,
            @NotBlank @Schema(description = "模板编码") String templateCode,
            @NotBlank @Schema(description = "渠道：PUSH/SMS/EMAIL/INBOX") String channel,
            @NotBlank @Schema(description = "分类") String category,
            @NotBlank @Schema(description = "语言区域") String locale,
            @Schema(description = "标题/主题模板；SMS 可空，EMAIL 必填") String titleTemplate,
            @NotBlank @Schema(description = "正文模板") String bodyTemplate,
            @Schema(description = "正文类型：TEXT/HTML，默认 TEXT") String contentType,
            @Schema(description = "占位符清单（JSON 数组文本）") String variables,
            @Schema(description = "是否隐藏预览") Boolean previewSensitive,
            @Schema(description = "状态：1启用 0停用") Short status
    ) {
    }

    @Schema(description = "通知模板导入项")
    public record TemplateImportItem(
            @Schema(description = "模板编码") String templateCode,
            @Schema(description = "渠道：PUSH/SMS/EMAIL/INBOX") String channel,
            @Schema(description = "分类") String category,
            @Schema(description = "语言区域") String locale,
            @Schema(description = "标题/主题模板") String titleTemplate,
            @Schema(description = "正文模板") String bodyTemplate,
            @Schema(description = "正文类型：TEXT/HTML") String contentType,
            @Schema(description = "占位符清单（JSON 数组文本）") String variables,
            @Schema(description = "状态：1启用 0停用") Short status
    ) {
    }

    @Schema(description = "批量导入通知模板")
    public record TemplateImport(
            @NotEmpty
            @Size(max = 2000)
            @Schema(description = "模板列表，单次最多 2000 条")
            List<TemplateImportItem> items
    ) {
    }

    @Schema(description = "模板渲染预览：传 templateCode 从库取文案，或直接传 title/body")
    public record TemplatePreview(
            @Schema(description = "模板编码（取库中文案时用）") String templateCode,
            @Schema(description = "渠道（配合 templateCode+locale 定位）") String channel,
            @Schema(description = "语言区域（配合 templateCode 定位）") String locale,
            @Schema(description = "原始标题模板（直接预览时用，优先于库）") String titleTemplate,
            @Schema(description = "原始正文模板（直接预览时用，优先于库）") String bodyTemplate,
            @Schema(description = "正文类型：TEXT/HTML") String contentType,
            @Schema(description = "模板变量（占位符→值）") java.util.Map<String, String> variables
    ) {
    }

    @Schema(description = "测试发送")
    public record TemplateTestSend(
            @NotBlank @Schema(description = "模板编码") String templateCode,
            @NotBlank @Schema(description = "渠道：PUSH/SMS/EMAIL/INBOX") String channel,
            @Schema(description = "语言区域") String locale,
            @Schema(description = "收件人用户ID（PUSH/INBOX）") String userId,
            @Schema(description = "收件人手机号（SMS）") String phone,
            @Schema(description = "收件人邮箱（EMAIL）") String email,
            @Schema(description = "模板变量（占位符→值）") java.util.Map<String, String> variables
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
