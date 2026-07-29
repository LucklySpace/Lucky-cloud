package com.xy.lucky.translation.provider;

import com.xy.lucky.rpc.api.translation.dto.TranslationProviderInfo;
import com.xy.lucky.rpc.api.translation.enums.TranslationProviderType;
import org.springframework.stereotype.Component;

/**
 * 开发与降级 Provider：不调用外部接口，保证翻译模块没有密钥也能启动。
 */
@Component
public class NoopTranslationProvider implements TranslationProvider {

    @Override
    public TranslationProviderType type() {
        return TranslationProviderType.NOOP;
    }

    @Override
    public String code() {
        return "noop";
    }

    @Override
    public boolean enabled() {
        return true;
    }

    @Override
    public TranslationProviderResult translate(TranslationProviderRequest request) {
        return new TranslationProviderResult(request.text(), "noop", code());
    }

    @Override
    public TranslationProviderInfo info() {
        return new TranslationProviderInfo(type(), code(), true, "noop", null);
    }
}
