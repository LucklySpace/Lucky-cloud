package com.xy.lucky.translation.provider;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.xy.lucky.rpc.api.translation.dto.TranslationProviderInfo;
import com.xy.lucky.rpc.api.translation.enums.TranslationProviderType;
import com.xy.lucky.translation.config.TranslationProperties;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.http.MediaType;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.Map;

public class CustomHttpTranslationProvider implements TranslationProvider {

    private final String code;
    private final TranslationProperties.Provider properties;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;

    public CustomHttpTranslationProvider(
            String code,
            TranslationProperties.Provider properties,
            ObjectMapper objectMapper,
            RestClient.Builder restClientBuilder) {
        this.code = code;
        this.properties = properties;
        this.objectMapper = objectMapper;
        HttpClientSettings settings = HttpClientSettings.defaults()
                .withConnectTimeout(properties.getConnectTimeout())
                .withReadTimeout(properties.getReadTimeout());
        this.restClient = restClientBuilder.clone()
                .requestFactory(ClientHttpRequestFactoryBuilder.jdk().build(settings))
                .build();
    }

    @Override
    public TranslationProviderType type() {
        return TranslationProviderType.CUSTOM_HTTP;
    }

    @Override
    public String code() {
        return code;
    }

    @Override
    public boolean enabled() {
        return properties.isEnabled() && StringUtils.hasText(properties.getEndpoint());
    }

    @Override
    public TranslationProviderResult translate(TranslationProviderRequest request) {
        if (!enabled()) {
            throw new IllegalStateException("custom translation adapter is disabled: " + code);
        }
        try {
            Map<String, Object> payload = Map.of(
                    "text", request.text(),
                    "sourceLang", request.sourceLang(),
                    "targetLang", request.targetLang(),
                    "style", request.style(),
                    "providerCode", code
            );
            String body = restClient.post()
                    .uri(properties.getEndpoint())
                    .contentType(MediaType.APPLICATION_JSON)
                    .headers(headers -> {
                        if (StringUtils.hasText(properties.getApiKey())) {
                            headers.setBearerAuth(properties.getApiKey());
                        }
                        properties.getHeaders().forEach(headers::add);
                    })
                    .body(payload)
                    .retrieve()
                    .body(String.class);
            String translated = readPath(objectMapper.readTree(body == null ? "" : body), properties.getResponsePath());
            if (!StringUtils.hasText(translated)) {
                throw new IllegalStateException("custom translation adapter response missing " + properties.getResponsePath());
                }
            return new TranslationProviderResult(translated.trim(), properties.getModelName(), code);
        } catch (RestClientResponseException ex) {
            throw new IllegalStateException("custom translation adapter failed: " + ex.getStatusCode(), ex);
        } catch (Exception ex) {
            throw new IllegalStateException("custom translation adapter request failed: " + code, ex);
        }
    }

    @Override
    public TranslationProviderInfo info() {
        return new TranslationProviderInfo(type(), code, enabled(), properties.getModelName(), properties.getEndpoint());
    }

    private String readPath(JsonNode root, String path) {
        JsonNode node = root;
        String actualPath = StringUtils.hasText(path) ? path : "translatedText";
        for (String part : actualPath.split("\\.")) {
            node = node.path(part);
        }
        return node.asText();
    }
}
