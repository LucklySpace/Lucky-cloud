package com.xy.lucky.rpc.api.translation.enums;

public enum TranslationProviderType {
    NOOP,
    OPENAI_COMPATIBLE,
    CUSTOM_HTTP,
    GOOGLE,
    DEEPL,
    GEMINI,
    QWEN,
    TENCENT,
    ALIYUN,
    VOLCANO;

    public static TranslationProviderType of(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return TranslationProviderType.valueOf(value.trim().toUpperCase().replace("-", "_"));
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }
}
