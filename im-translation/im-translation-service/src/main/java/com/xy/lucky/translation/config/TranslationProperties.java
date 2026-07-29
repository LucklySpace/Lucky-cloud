package com.xy.lucky.translation.config;

import com.xy.lucky.rpc.api.translation.enums.TranslationProviderType;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

@Data
@ConfigurationProperties(prefix = "lucky.im.translation")
public class TranslationProperties {

    private boolean enabled = true;
    private TranslationProviderType defaultProvider = TranslationProviderType.NOOP;
    private Duration cacheTtl = Duration.ofDays(30);
    private int maxTextLength = 5000;
    private Provider openaiCompatible = new Provider();
    private Provider customHttp = new Provider();
    private Map<String, Provider> adapters = new HashMap<>();

    @Data
    public static class Provider {
        private boolean enabled;
        private String endpoint;
        private String apiKey;
        private String modelName;
        private Duration connectTimeout = Duration.ofSeconds(3);
        private Duration readTimeout = Duration.ofSeconds(15);
        private Map<String, String> headers = new HashMap<>();
        /**
         * 自定义中间件响应字段路径，例如 translatedText 或 data.text。
         */
        private String responsePath = "translatedText";
    }
}
