package com.xy.lucky.rpc.api.translation.dto;

import com.xy.lucky.rpc.api.translation.enums.TranslationProviderType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

import java.io.Serial;
import java.io.Serializable;

@Schema(description = "消息翻译命令")
public class TranslationCommand implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "消息 ID；有消息 ID 时会写入持久缓存")
    private String messageId;

    @NotBlank
    @Schema(description = "原文")
    private String text;

    @Schema(description = "源语言；空值时自动识别")
    private String sourceLang;

    @NotBlank
    @Schema(description = "目标语言，如 zh-CN/en/ja/ko")
    private String targetLang;

    @Schema(description = "翻译风格：DEFAULT/BUSINESS/CASUAL/FORMAL")
    private String style;

    @Schema(description = "指定供应商；空值使用默认供应商")
    private TranslationProviderType provider;

    @Schema(description = "自定义供应商编码；用于区分多套自建翻译中间件")
    private String providerCode;

    @Schema(description = "是否跳过 Redis/DB 缓存，强制重新翻译")
    private Boolean refresh = false;

    public String getMessageId() {
        return messageId;
    }

    public void setMessageId(String messageId) {
        this.messageId = messageId;
    }

    public String getText() {
        return text;
    }

    public void setText(String text) {
        this.text = text;
    }

    public String getSourceLang() {
        return sourceLang;
    }

    public void setSourceLang(String sourceLang) {
        this.sourceLang = sourceLang;
    }

    public String getTargetLang() {
        return targetLang;
    }

    public void setTargetLang(String targetLang) {
        this.targetLang = targetLang;
    }

    public String getStyle() {
        return style;
    }

    public void setStyle(String style) {
        this.style = style;
    }

    public TranslationProviderType getProvider() {
        return provider;
    }

    public void setProvider(TranslationProviderType provider) {
        this.provider = provider;
    }

    public String getProviderCode() {
        return providerCode;
    }

    public void setProviderCode(String providerCode) {
        this.providerCode = providerCode;
    }

    public Boolean getRefresh() {
        return refresh;
    }

    public void setRefresh(Boolean refresh) {
        this.refresh = refresh;
    }
}
