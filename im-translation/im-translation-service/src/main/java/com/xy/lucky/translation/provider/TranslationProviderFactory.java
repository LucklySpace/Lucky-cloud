package com.xy.lucky.translation.provider;

import tools.jackson.databind.ObjectMapper;
import com.xy.lucky.rpc.api.translation.dto.TranslationProviderInfo;
import com.xy.lucky.rpc.api.translation.enums.TranslationProviderType;
import com.xy.lucky.translation.config.TranslationProperties;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Component
public class TranslationProviderFactory {

    private final TranslationProperties properties;
    private final Map<String, TranslationProvider> providersByCode = new LinkedHashMap<>();
    private final Map<TranslationProviderType, TranslationProvider> providersByType = new LinkedHashMap<>();

    public TranslationProviderFactory(TranslationProperties properties,
                                      ObjectMapper objectMapper,
                                      RestClient.Builder restClientBuilder,
                                      List<TranslationProvider> providers) {
        this.properties = properties;
        providers.forEach(this::register);
        if (properties.getCustomHttp() != null) {
            register(new CustomHttpTranslationProvider(
                    "custom-http", properties.getCustomHttp(), objectMapper, restClientBuilder));
        }
        properties.getAdapters().forEach((code, config) ->
                register(new CustomHttpTranslationProvider(
                        normalizeCode(code), config, objectMapper, restClientBuilder)));
    }

    public TranslationProvider choose(TranslationProviderType type, String providerCode) {
        if (StringUtils.hasText(providerCode)) {
            TranslationProvider provider = providersByCode.get(normalizeCode(providerCode));
            if (provider != null && provider.enabled()) {
                return provider;
            }
        }
        TranslationProviderType actualType = type == null ? properties.getDefaultProvider() : type;
        if (actualType == TranslationProviderType.CUSTOM_HTTP) {
            return providersByCode.values().stream()
                    .filter(provider -> provider.type() == TranslationProviderType.CUSTOM_HTTP)
                    .filter(TranslationProvider::enabled)
                    .findFirst()
                    .orElse(noop());
        }
        TranslationProvider provider = providersByType.get(actualType);
        return provider != null && provider.enabled() ? provider : noop();
    }

    public List<TranslationProviderInfo> infos() {
        return new ArrayList<>(providersByCode.values().stream()
                .map(TranslationProvider::info)
                .toList());
    }

    private void register(TranslationProvider provider) {
        providersByCode.put(normalizeCode(provider.code()), provider);
        providersByType.putIfAbsent(provider.type(), provider);
    }

    private TranslationProvider noop() {
        return providersByType.get(TranslationProviderType.NOOP);
    }

    private String normalizeCode(String code) {
        return code == null ? "" : code.trim().toLowerCase(Locale.ROOT);
    }
}
