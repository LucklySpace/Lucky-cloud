package com.xy.lucky.push.provider;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.xy.lucky.push.config.PushProperties;
import com.xy.lucky.push.domain.PushDevicePo;
import com.xy.lucky.push.domain.PushTaskPo;
import com.xy.lucky.rpc.api.push.enums.PushChannel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.StringUtils;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@Slf4j
@Component
public class HuaweiPushProvider implements PushProvider {

    private static final String SUCCESS_CODE = "80000000";

    private final PushProperties.Provider properties;
    private final PushPayloadFactory payloadFactory;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;

    private volatile String accessToken;
    private volatile Instant accessTokenExpireAt;

    public HuaweiPushProvider(PushProperties properties,
                              PushPayloadFactory payloadFactory,
                              ObjectMapper objectMapper,
                              RestClient.Builder restClientBuilder) {
        this.properties = properties.getHuawei();
        this.payloadFactory = payloadFactory;
        this.objectMapper = objectMapper;
        HttpClientSettings settings = HttpClientSettings.defaults()
                .withConnectTimeout(Duration.ofMillis(Math.max(1000, this.properties.getConnectTimeoutMs())))
                .withReadTimeout(Duration.ofMillis(Math.max(1000, this.properties.getReadTimeoutMs())));
        this.restClient = restClientBuilder.clone()
                .requestFactory(ClientHttpRequestFactoryBuilder.jdk().build(settings))
                .build();
    }

    @Override
    public PushChannel channel() {
        return PushChannel.HUAWEI;
    }

    @Override
    public boolean enabled() {
        return properties.isEnabled()
                && StringUtils.hasText(properties.getAppId())
                && StringUtils.hasText(properties.getAppSecret())
                && StringUtils.hasText(properties.getEndpoint())
                && StringUtils.hasText(properties.getAuthTokenEndpoint());
    }

    @Override
    public ProviderPushResult send(PushDevicePo device, PushTaskPo task) {
        if (!enabled()) {
            return ProviderPushResult.skipped("HUAWEI 未启用或凭证不完整");
        }
        if (!StringUtils.hasText(device.getToken())) {
            return ProviderPushResult.invalidToken("EMPTY_TOKEN", "Huawei token is empty");
        }
        try {
            PushMessagePayload payload = payloadFactory.build(task, device);
            ResponseEntity<String> response;
            try {
                response = restClient.post()
                    .uri(resolveSendEndpoint())
                    .header("Authorization", "Bearer " + accessToken())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(buildRequestBody(device, payload))
                    .retrieve()
                    .toEntity(String.class);
            } catch (RestClientResponseException e) {
                return ProviderPushResult.failed("HUAWEI_HTTP_" + e.getStatusCode().value(), e.getResponseBodyAsString());
            }
            String body = response.getBody() == null ? "" : response.getBody();
            JsonNode root = objectMapper.readTree(body);
            String code = root.path("code").asText();
            String requestId = root.path("requestId").asText(null);
            if (SUCCESS_CODE.equals(code)) {
                return ProviderPushResult.sent(requestId);
            }
            String message = root.path("msg").asText(body);
            if (InvalidTokenClassifier.isHuaweiInvalidToken(code, message)) {
                return ProviderPushResult.invalidToken(code, message);
            }
            return ProviderPushResult.failed(code, message);
        } catch (Exception e) {
            log.warn("华为推送失败: taskId={}, deviceId={}, err={}", task.getTaskId(), device.getDeviceId(), e.getMessage());
            return ProviderPushResult.failed("HUAWEI_ERROR", e.getMessage());
        }
    }

    private Map<String, Object> buildRequestBody(PushDevicePo device, PushMessagePayload payload) throws Exception {
        Map<String, Object> message = new LinkedHashMap<>();
        message.put("token", List.of(device.getToken()));
        message.put("data", objectMapper.writeValueAsString(payload.data()));
        if (!payload.silent()) {
            message.put("notification", Map.of("title", payload.title(), "body", payload.body()));
        }
        Map<String, Object> android = new LinkedHashMap<>();
        android.put("ttl", payload.ttlSeconds() + "s");
        android.put("urgency", payload.highPriority() ? "HIGH" : "NORMAL");
        if (StringUtils.hasText(payload.collapseKey())) {
            android.put("collapse_key", payload.collapseKey());
        }
        message.put("android", android);
        return Map.of(
                "validate_only", properties.isDryRun(),
                "message", message
        );
    }

    private String resolveSendEndpoint() {
        String endpoint = properties.getEndpoint();
        return endpoint.contains("%s") ? String.format(endpoint, properties.getAppId()) : endpoint;
    }

    private String accessToken() throws Exception {
        Instant now = Instant.now();
        if (StringUtils.hasText(accessToken) && accessTokenExpireAt != null && accessTokenExpireAt.isAfter(now.plusSeconds(60))) {
            return accessToken;
        }
        synchronized (this) {
            now = Instant.now();
            if (StringUtils.hasText(accessToken) && accessTokenExpireAt != null && accessTokenExpireAt.isAfter(now.plusSeconds(60))) {
                return accessToken;
            }
            MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
            form.add("grant_type", "client_credentials");
            form.add("client_id", properties.getAppId());
            form.add("client_secret", properties.getAppSecret());
            String responseBody;
            try {
                responseBody = restClient.post()
                        .uri(properties.getAuthTokenEndpoint())
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .body(form)
                        .retrieve()
                        .body(String.class);
            } catch (RestClientResponseException e) {
                throw new IllegalStateException("Huawei token http " + e.getStatusCode().value()
                        + ": " + e.getResponseBodyAsString(), e);
            }
            JsonNode root = objectMapper.readTree(responseBody == null ? "" : responseBody);
            accessToken = root.path("access_token").asText();
            long expiresIn = Math.max(300, root.path("expires_in").asLong(3600));
            accessTokenExpireAt = Instant.now().plusSeconds(expiresIn);
            return accessToken;
        }
    }
}
