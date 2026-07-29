package com.xy.lucky.translation.provider;

public record TranslationProviderRequest(
        String text,
        String sourceLang,
        String targetLang,
        String style,
        String providerCode
) {
}
