package com.xy.lucky.rpc.api.translation.dto;

import com.xy.lucky.rpc.api.translation.enums.TranslationProviderType;
import com.xy.lucky.rpc.api.translation.enums.TranslationStatus;

import java.io.Serial;
import java.io.Serializable;

public class TranslationResult implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private String messageId;
    private String sourceLang;
    private String targetLang;
    private String translatedText;
    private TranslationProviderType provider;
    private String providerCode;
    private String modelName;
    private TranslationStatus status;
    private boolean cached;
    private String failReason;

    public static TranslationResult skipped(String text, String sourceLang, String targetLang) {
        TranslationResult result = new TranslationResult();
        result.setSourceLang(sourceLang);
        result.setTargetLang(targetLang);
        result.setTranslatedText(text);
        result.setProvider(TranslationProviderType.NOOP);
        result.setStatus(TranslationStatus.SKIPPED);
        result.setCached(true);
        return result;
    }

    public String getMessageId() {
        return messageId;
    }

    public void setMessageId(String messageId) {
        this.messageId = messageId;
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

    public String getTranslatedText() {
        return translatedText;
    }

    public void setTranslatedText(String translatedText) {
        this.translatedText = translatedText;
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

    public String getModelName() {
        return modelName;
    }

    public void setModelName(String modelName) {
        this.modelName = modelName;
    }

    public TranslationStatus getStatus() {
        return status;
    }

    public void setStatus(TranslationStatus status) {
        this.status = status;
    }

    public boolean isCached() {
        return cached;
    }

    public void setCached(boolean cached) {
        this.cached = cached;
    }

    public String getFailReason() {
        return failReason;
    }

    public void setFailReason(String failReason) {
        this.failReason = failReason;
    }
}
