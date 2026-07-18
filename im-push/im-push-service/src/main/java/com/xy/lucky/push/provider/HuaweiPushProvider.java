package com.xy.lucky.push.provider;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xy.lucky.push.config.PushProperties;
import com.xy.lucky.push.domain.PushDevicePo;
import com.xy.lucky.push.domain.PushTaskPo;
import com.xy.lucky.rpc.api.push.enums.PushChannel;
import lombok.extern.slf4j.Slf4j;
import okhttp3.FormBody;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@Slf4j
@Component
public class HuaweiPushProvider implements PushProvider {

    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");
    private static final String SUCCESS_CODE = "80000000";

    private final PushProperties.Provider properties;
    private final PushPayloadFactory payloadFactory;
    private final ObjectMapper objectMapper;
    private final OkHttpClient httpClient;

    private volatile String accessToken;
    private volatile Instant accessTokenExpireAt;

    public HuaweiPushProvider(PushProperties properties, PushPayloadFactory payloadFactory, ObjectMapper objectMapper) {
        this.properties = properties.getHuawei();
        this.payloadFactory = payloadFactory;
        this.objectMapper = objectMapper;
        this.httpClient = new OkHttpClient.Builder()
                .connectTimeout(Math.max(1000, this.properties.getConnectTimeoutMs()), TimeUnit.MILLISECONDS)
                .readTimeout(Math.max(1000, this.properties.getReadTimeoutMs()), TimeUnit.MILLISECONDS)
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
            Request request = new Request.Builder()
                    .url(resolveSendEndpoint())
                    .header("Authorization", "Bearer " + accessToken())
                    .post(RequestBody.create(objectMapper.writeValueAsString(buildRequestBody(device, payload)), JSON))
                    .build();
            try (Response response = httpClient.newCall(request).execute()) {
                String body = response.body() == null ? "" : response.body().string();
                if (!response.isSuccessful()) {
                    return ProviderPushResult.failed("HUAWEI_HTTP_" + response.code(), body);
                }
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
            }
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
            RequestBody body = new FormBody.Builder()
                    .add("grant_type", "client_credentials")
                    .add("client_id", properties.getAppId())
                    .add("client_secret", properties.getAppSecret())
                    .build();
            Request request = new Request.Builder().url(properties.getAuthTokenEndpoint()).post(body).build();
            try (Response response = httpClient.newCall(request).execute()) {
                String responseBody = response.body() == null ? "" : response.body().string();
                if (!response.isSuccessful()) {
                    throw new IllegalStateException("Huawei token http " + response.code() + ": " + responseBody);
                }
                JsonNode root = objectMapper.readTree(responseBody);
                accessToken = root.path("access_token").asText();
                long expiresIn = Math.max(300, root.path("expires_in").asLong(3600));
                accessTokenExpireAt = Instant.now().plusSeconds(expiresIn);
                return accessToken;
            }
        }
    }
}
