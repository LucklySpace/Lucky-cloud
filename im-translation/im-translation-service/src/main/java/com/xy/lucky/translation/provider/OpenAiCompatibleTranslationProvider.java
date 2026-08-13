package com.xy.lucky.translation.provider;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.xy.lucky.rpc.api.translation.dto.TranslationProviderInfo;
import com.xy.lucky.rpc.api.translation.enums.TranslationProviderType;
import com.xy.lucky.translation.config.TranslationProperties;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.List;
import java.util.Map;

@Component
public class OpenAiCompatibleTranslationProvider implements TranslationProvider {

    private final ObjectMapper objectMapper;
    private final TranslationProperties.Provider properties;
    private final RestClient restClient;

    public OpenAiCompatibleTranslationProvider(
            ObjectMapper objectMapper,
            TranslationProperties properties,
            RestClient.Builder restClientBuilder) {
        this.objectMapper = objectMapper;
        this.properties = properties.getOpenaiCompatible();
        HttpClientSettings settings = HttpClientSettings.defaults()
                .withConnectTimeout(this.properties.getConnectTimeout())
                .withReadTimeout(this.properties.getReadTimeout());
        this.restClient = restClientBuilder.clone()
                .requestFactory(ClientHttpRequestFactoryBuilder.jdk().build(settings))
                .build();
    }

    @Override
    public TranslationProviderType type() {
        return TranslationProviderType.OPENAI_COMPATIBLE;
    }

    @Override
    public String code() {
        return "openai-compatible";
    }

    @Override
    public boolean enabled() {
        return properties.isEnabled()
                && StringUtils.hasText(properties.getEndpoint())
                && StringUtils.hasText(properties.getApiKey())
                && StringUtils.hasText(properties.getModelName());
    }

    @Override
    public TranslationProviderResult translate(TranslationProviderRequest request) {
        if (!enabled()) {
            throw new IllegalStateException("openai-compatible provider is disabled");
        }
        try {
            Map<String, Object> payload = Map.of(
                    "model", properties.getModelName(),
                    "temperature", 0,
                    "messages", List.of(
                            Map.of("role", "system", "content", systemPrompt(request)),
                            Map.of("role", "user", "content", request.text())
                    )
            );
            String body = restClient.post()
                    .uri(properties.getEndpoint())
                    .contentType(MediaType.APPLICATION_JSON)
                    .headers(headers -> {
                        headers.setBearerAuth(properties.getApiKey());
                        properties.getHeaders().forEach(headers::add);
                    })
                    .body(payload)
                    .retrieve()
                    .body(String.class);
            JsonNode root = objectMapper.readTree(body == null ? "" : body);
            String text = root.path("choices").path(0).path("message").path("content").asText();
            if (!StringUtils.hasText(text)) {
                throw new IllegalStateException("openai-compatible response missing choices[0].message.content");
            }
            return new TranslationProviderResult(text.trim(), properties.getModelName(), code());
        } catch (RestClientResponseException ex) {
            throw new IllegalStateException("openai-compatible translate failed: " + ex.getStatusCode(), ex);
        } catch (Exception ex) {
            throw new IllegalStateException("openai-compatible translate request failed", ex);
        }
    }

    @Override
    public TranslationProviderInfo info() {
        return new TranslationProviderInfo(type(), code(), enabled(), properties.getModelName(), properties.getEndpoint());
    }

    private String systemPrompt(TranslationProviderRequest request) {
        return """
                You are a professional IM translator.
                Keep emoji, URLs, markdown, mentions and code blocks unchanged.
                Only output translated text.
                Source language: %s
                Target language: %s
                Tone/style: %s
                """.formatted(request.sourceLang(), request.targetLang(), request.style());
    }
}
