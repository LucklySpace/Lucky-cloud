package com.xy.lucky.translation.provider;

public record TranslationProviderResult(
        String translatedText,
        String modelName,
        String providerCode
) {
}
