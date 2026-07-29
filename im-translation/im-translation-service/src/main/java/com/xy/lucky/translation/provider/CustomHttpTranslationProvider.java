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
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.TimeUnit;

public class CustomHttpTranslationProvider implements TranslationProvider {

    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");

    private final String code;
    private final TranslationProperties.Provider properties;
    private final ObjectMapper objectMapper;
    private final OkHttpClient httpClient;

    public CustomHttpTranslationProvider(String code, TranslationProperties.Provider properties, ObjectMapper objectMapper) {
        this.code = code;
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.httpClient = new OkHttpClient.Builder()
                .connectTimeout(properties.getConnectTimeout().toMillis(), TimeUnit.MILLISECONDS)
                .readTimeout(properties.getReadTimeout().toMillis(), TimeUnit.MILLISECONDS)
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
            Request.Builder builder = new Request.Builder()
                    .url(properties.getEndpoint())
                    .post(RequestBody.create(objectMapper.writeValueAsString(payload), JSON))
                    .addHeader("Content-Type", "application/json");
            if (StringUtils.hasText(properties.getApiKey())) {
                builder.addHeader("Authorization", "Bearer " + properties.getApiKey());
            }
            properties.getHeaders().forEach(builder::addHeader);
            try (Response response = httpClient.newCall(builder.build()).execute()) {
                String body = response.body() == null ? "" : response.body().string();
                if (!response.isSuccessful()) {
                    throw new IllegalStateException("custom translation adapter failed: " + response.code());
                }
                String translated = readPath(objectMapper.readTree(body), properties.getResponsePath());
                if (!StringUtils.hasText(translated)) {
                    throw new IllegalStateException("custom translation adapter response missing " + properties.getResponsePath());
                }
                return new TranslationProviderResult(translated.trim(), properties.getModelName(), code);
            }
        } catch (IOException ex) {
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
