package com.xy.lucky.translation.provider;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xy.lucky.rpc.api.translation.dto.TranslationProviderInfo;
import com.xy.lucky.rpc.api.translation.enums.TranslationProviderType;
import com.xy.lucky.translation.config.TranslationProperties;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@Component
public class OpenAiCompatibleTranslationProvider implements TranslationProvider {

    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");

    private final ObjectMapper objectMapper;
    private final TranslationProperties.Provider properties;
    private final OkHttpClient httpClient;

    public OpenAiCompatibleTranslationProvider(ObjectMapper objectMapper, TranslationProperties properties) {
        this.objectMapper = objectMapper;
        this.properties = properties.getOpenaiCompatible();
        this.httpClient = new OkHttpClient.Builder()
                .connectTimeout(this.properties.getConnectTimeout().toMillis(), TimeUnit.MILLISECONDS)
                .readTimeout(this.properties.getReadTimeout().toMillis(), TimeUnit.MILLISECONDS)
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
            Request.Builder builder = new Request.Builder()
                    .url(properties.getEndpoint())
                    .post(RequestBody.create(objectMapper.writeValueAsString(payload), JSON))
                    .addHeader("Authorization", "Bearer " + properties.getApiKey())
                    .addHeader("Content-Type", "application/json");
            properties.getHeaders().forEach(builder::addHeader);
            try (Response response = httpClient.newCall(builder.build()).execute()) {
                String body = response.body() == null ? "" : response.body().string();
                if (!response.isSuccessful()) {
                    throw new IllegalStateException("openai-compatible translate failed: " + response.code());
                }
                JsonNode root = objectMapper.readTree(body);
                String text = root.path("choices").path(0).path("message").path("content").asText();
                if (!StringUtils.hasText(text)) {
                    throw new IllegalStateException("openai-compatible response missing choices[0].message.content");
                }
                return new TranslationProviderResult(text.trim(), properties.getModelName(), code());
            }
        } catch (IOException ex) {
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
