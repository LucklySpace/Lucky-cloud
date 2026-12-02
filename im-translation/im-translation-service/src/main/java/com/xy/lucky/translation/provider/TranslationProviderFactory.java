package com.xy.lucky.translation.provider;

import tools.jackson.databind.ObjectMapper;
import com.xy.lucky.general.exception.BusinessException;
import com.xy.lucky.general.response.domain.ResultCode;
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

    /**
     * 选供应商:请求<b>指定</b>了 providerCode / provider 类型而其不存在或未启用 → 抛业务异常(不得静默换成 NOOP,
     * 否则调用方拿到「原文当译文」却不自知);未指定时按默认类型解析,默认不可用才兜底 NOOP(门面据此返回 SKIPPED)。
     */
    public TranslationProvider choose(TranslationProviderType type, String providerCode) {
        if (StringUtils.hasText(providerCode)) {
            TranslationProvider provider = providersByCode.get(normalizeCode(providerCode));
            if (provider == null || !provider.enabled()) {
                throw new BusinessException(ResultCode.PARAM_ERROR, "translation provider not available: " + providerCode);
            }
            return provider;
        }
        if (type != null && type != TranslationProviderType.NOOP) {
            TranslationProvider provider = byType(type);
            if (provider == null) {
                throw new BusinessException(ResultCode.PARAM_ERROR, "translation provider not available: " + type);
            }
            return provider;
        }
        TranslationProvider provider = byType(properties.getDefaultProvider());
        return provider != null ? provider : noop();
    }

    /** 按类型解析已启用的供应商(CUSTOM_HTTP 取首个启用的自定义适配器);无则 null。 */
    private TranslationProvider byType(TranslationProviderType type) {
        if (type == TranslationProviderType.CUSTOM_HTTP) {
            return providersByCode.values().stream()
                    .filter(provider -> provider.type() == TranslationProviderType.CUSTOM_HTTP)
                    .filter(TranslationProvider::enabled)
                    .findFirst()
                    .orElse(null);
        }
        TranslationProvider provider = providersByType.get(type);
        return provider != null && provider.enabled() ? provider : null;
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
