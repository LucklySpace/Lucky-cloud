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
import java.util.Locale;
import java.util.concurrent.TimeUnit;

@Slf4j
@Component
public class XiaomiPushProvider implements PushProvider {

    private static final String CN_ENDPOINT = "https://api.xmpush.xiaomi.com/v3/message/regid";
    private static final String GLOBAL_ENDPOINT = "https://api.xmpush.global.xiaomi.com/v3/message/regid";
    private static final String EUROPE_ENDPOINT = "https://fr-api.xmpush.global.xiaomi.com/v3/message/regid";
    private static final String RUSSIA_ENDPOINT = "https://ru-api.xmpush.global.xiaomi.com/v3/message/regid";
    private static final String INDIA_ENDPOINT = "https://idmb-api.xmpush.global.xiaomi.com/v3/message/regid";

    private final PushProperties.Provider properties;
    private final PushPayloadFactory payloadFactory;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;

    public XiaomiPushProvider(PushProperties properties,
                              PushPayloadFactory payloadFactory,
                              ObjectMapper objectMapper,
                              RestClient.Builder restClientBuilder) {
        this.properties = properties.getXiaomi();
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
        return PushChannel.XIAOMI;
    }

    @Override
    public boolean enabled() {
        return properties.isEnabled()
                && StringUtils.hasText(properties.getAppSecret());
    }

    @Override
    public ProviderPushResult send(PushDevicePo device, PushTaskPo task) {
        if (!enabled()) {
            return ProviderPushResult.skipped("XIAOMI 未启用或凭证不完整");
        }
        if (!StringUtils.hasText(device.getToken())) {
            return ProviderPushResult.invalidToken("EMPTY_TOKEN", "Xiaomi regId is empty");
        }
        String packageName = StringUtils.hasText(device.getPackageName()) ? device.getPackageName() : properties.getPackageName();
        if (!StringUtils.hasText(packageName)) {
            return ProviderPushResult.skipped("XIAOMI packageName missing");
        }
        if (properties.isDryRun()) {
            return ProviderPushResult.skipped("XIAOMI dry-run enabled");
        }
        try {
            PushMessagePayload payload = payloadFactory.build(task, device);
            MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
            form.add("registration_id", device.getToken());
            form.add("restricted_package_name", packageName);
            form.add("title", payload.title());
            form.add("description", payload.body());
            form.add("payload", objectMapper.writeValueAsString(payload.data()));
            form.add("notify_type", "-1");
            form.add("pass_through", payload.silent() ? "1" : "0");
            form.add("time_to_live", String.valueOf(TimeUnit.SECONDS.toMillis(payload.ttlSeconds())));
            if (StringUtils.hasText(payload.collapseKey())) {
                form.add("extra.jobkey", payload.collapseKey());
            }
            ResponseEntity<String> response;
            try {
                response = restClient.post()
                    .uri(resolveEndpoint())
                    .header("Authorization", "key=" + properties.getAppSecret())
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .toEntity(String.class);
            } catch (RestClientResponseException e) {
                return ProviderPushResult.failed("XIAOMI_HTTP_" + e.getStatusCode().value(), e.getResponseBodyAsString());
            }
            String body = response.getBody() == null ? "" : response.getBody();
            JsonNode root = objectMapper.readTree(body);
            int code = root.path("code").asInt(-1);
            if (code == 0) {
                String messageId = root.path("data").path("id").asText(null);
                return ProviderPushResult.sent(messageId);
            }
            String reason = root.path("reason").asText(body);
            if (InvalidTokenClassifier.isXiaomiInvalidToken(code, reason)) {
                return ProviderPushResult.invalidToken(String.valueOf(code), reason);
            }
            return ProviderPushResult.failed(String.valueOf(code), reason);
        } catch (Exception e) {
            log.warn("小米推送失败: taskId={}, deviceId={}, err={}", task.getTaskId(), device.getDeviceId(), e.getMessage());
            return ProviderPushResult.failed("XIAOMI_ERROR", e.getMessage());
        }
    }

    private String resolveEndpoint() {
        if (StringUtils.hasText(properties.getEndpoint())) {
            return properties.getEndpoint();
        }
        return switch ((properties.getRegion() == null ? "cn" : properties.getRegion()).toLowerCase(Locale.ROOT)) {
            case "global" -> GLOBAL_ENDPOINT;
            case "eu", "europe" -> EUROPE_ENDPOINT;
            case "ru", "russia" -> RUSSIA_ENDPOINT;
            case "in", "india" -> INDIA_ENDPOINT;
            default -> CN_ENDPOINT;
        };
    }
}
