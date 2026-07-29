package com.xy.lucky.translation.provider;

import com.xy.lucky.rpc.api.translation.dto.TranslationProviderInfo;
import com.xy.lucky.rpc.api.translation.enums.TranslationProviderType;

public interface TranslationProvider {

    TranslationProviderType type();

    String code();

    boolean enabled();

    TranslationProviderResult translate(TranslationProviderRequest request);

    TranslationProviderInfo info();
}
