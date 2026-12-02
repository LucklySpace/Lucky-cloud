package com.xy.lucky.rpc.api.push.dto;

import com.xy.lucky.rpc.api.push.enums.NotificationChannel;
import com.xy.lucky.rpc.api.push.enums.PushCategory;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;
import java.util.Map;

/**
 * 统一通知发送命令（渠道无关）：按模板 code 渲染，向一批收件人的若干渠道触达。
 *
 * <p>典型：{@code send("verify.code", [EMAIL,SMS], [{userId,phone,email}], {code:"1234"}, ...)}。
 * channels 为空时取模板已配置的渠道全集。variables 填模板占位符。idempotencyKey 用于去重（同 key 只发一次）。
 * expireSeconds 是投递时效（超时未投出即放弃，验证码类必填），context 是调用方审计上下文（不进模板）。</p>
 */
@Schema(description = "统一通知发送命令")
public class NotificationSendCommand implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "模板 code", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank
    private String templateCode;

    @Schema(description = "目标渠道；为空则用模板配置的全部渠道")
    private List<NotificationChannel> channels;

    @Schema(description = "收件人", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty
    @Valid
    private List<NotificationRecipient> recipients;

    @Schema(description = "模板变量（占位符 → 值）")
    private Map<String, String> variables;

    @Schema(description = "语言（模板多语言选择），空则按收件人/默认兜底")
    private String locale;

    @Schema(description = "分类（偏好/免打扰/优先级用）")
    private PushCategory category;

    @Schema(description = "幂等键：同 key 只发一次；空则不做业务去重")
    private String idempotencyKey;

    @Schema(description = "投递时效（秒）：超过该时长仍未投出则放弃（如验证码有效期）；空则用渠道默认")
    private Integer expireSeconds;

    @Schema(description = "调用方上下文（审计/埋点透传，不参与模板渲染），键见 NotificationContext")
    private Map<String, String> context;

    public String getTemplateCode() {
        return templateCode;
    }

    public void setTemplateCode(String templateCode) {
        this.templateCode = templateCode;
    }

    public List<NotificationChannel> getChannels() {
        return channels;
    }

    public void setChannels(List<NotificationChannel> channels) {
        this.channels = channels;
    }

    public List<NotificationRecipient> getRecipients() {
        return recipients;
    }

    public void setRecipients(List<NotificationRecipient> recipients) {
        this.recipients = recipients;
    }

    public Map<String, String> getVariables() {
        return variables;
    }

    public void setVariables(Map<String, String> variables) {
        this.variables = variables;
    }

    public String getLocale() {
        return locale;
    }

    public void setLocale(String locale) {
        this.locale = locale;
    }

    public PushCategory getCategory() {
        return category;
    }

    public void setCategory(PushCategory category) {
        this.category = category;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public void setIdempotencyKey(String idempotencyKey) {
        this.idempotencyKey = idempotencyKey;
    }

    public Integer getExpireSeconds() {
        return expireSeconds;
    }

    public void setExpireSeconds(Integer expireSeconds) {
        this.expireSeconds = expireSeconds;
    }

    public Map<String, String> getContext() {
        return context;
    }

    public void setContext(Map<String, String> context) {
        this.context = context;
    }
}
