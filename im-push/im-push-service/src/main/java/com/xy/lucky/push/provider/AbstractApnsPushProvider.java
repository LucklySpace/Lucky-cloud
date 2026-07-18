package com.xy.lucky.push.provider;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.ECDSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.xy.lucky.push.config.PushProperties;
import com.xy.lucky.push.domain.PushDevicePo;
import com.xy.lucky.push.domain.PushTaskPo;
import com.xy.lucky.rpc.api.push.enums.PushChannel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.interfaces.ECPrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;

@Slf4j
public abstract class AbstractApnsPushProvider implements PushProvider {

    private static final String PRODUCTION_ENDPOINT = "https://api.push.apple.com";
    private static final String SANDBOX_ENDPOINT = "https://api.sandbox.push.apple.com";

    private final PushProperties.Provider properties;
    private final PushPayloadFactory payloadFactory;
    private final ObjectMapper objectMapper;
    private final PushChannel channel;
    private final String pushType;
    private final HttpClient httpClient;

    private volatile ECPrivateKey privateKey;
    private volatile String cachedToken;
    private volatile Instant cachedTokenTime;

    protected AbstractApnsPushProvider(PushProperties.Provider properties,
                                       PushPayloadFactory payloadFactory,
                                       ObjectMapper objectMapper,
                                       PushChannel channel,
                                       String pushType) {
        this.properties = properties;
        this.payloadFactory = payloadFactory;
        this.objectMapper = objectMapper;
        this.channel = channel;
        this.pushType = pushType;
        this.httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_2)
                .connectTimeout(Duration.ofMillis(Math.max(1000, properties.getConnectTimeoutMs())))
                .build();
    }

    @Override
    public PushChannel channel() {
        return channel;
    }

    @Override
    public boolean enabled() {
        return properties.isEnabled()
                && StringUtils.hasText(properties.getTeamId())
                && StringUtils.hasText(properties.getKeyId())
                && StringUtils.hasText(resolveTopic())
                && (StringUtils.hasText(properties.getAuthKeyPath()) || StringUtils.hasText(properties.getAuthKeyContent()));
    }

    @Override
    public ProviderPushResult send(PushDevicePo device, PushTaskPo task) {
        if (!enabled()) {
            return ProviderPushResult.skipped(channel + " 未启用或 APNs 凭证不完整");
        }
        if (!StringUtils.hasText(device.getToken())) {
            return ProviderPushResult.invalidToken("EMPTY_TOKEN", "APNs token is empty");
        }
        if (properties.isDryRun()) {
            return ProviderPushResult.skipped(channel + " dry-run enabled");
        }
        try {
            PushMessagePayload payload = payloadFactory.build(task, device);
            HttpResponse<String> response = httpClient.send(buildRequest(device.getToken(), payload),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() == 200) {
                return ProviderPushResult.sent(response.headers().firstValue("apns-id").orElse(null));
            }
            String reason = apnsReason(response.body());
            if (isInvalidToken(response.statusCode(), reason)) {
                return ProviderPushResult.invalidToken(reason, response.body());
            }
            return ProviderPushResult.failed(reason, response.body());
        } catch (Exception e) {
            log.warn("APNs 推送失败: taskId={}, deviceId={}, err={}", task.getTaskId(), device.getDeviceId(), e.getMessage());
            return ProviderPushResult.failed("APNS_ERROR", e.getMessage());
        }
    }

    private HttpRequest buildRequest(String token, PushMessagePayload payload) throws Exception {
        String endpoint = StringUtils.hasText(properties.getEndpoint())
                ? properties.getEndpoint()
                : (properties.isProduction() ? PRODUCTION_ENDPOINT : SANDBOX_ENDPOINT);
        String encodedToken = URLEncoder.encode(token, StandardCharsets.UTF_8);
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(endpoint + "/3/device/" + encodedToken))
                .timeout(Duration.ofMillis(Math.max(1000, properties.getReadTimeoutMs())))
                .header("authorization", "bearer " + authorizationToken())
                .header("apns-topic", resolveTopic())
                .header("apns-push-type", channel == PushChannel.APNS_VOIP ? "voip" : (payload.silent() ? "background" : pushType))
                .header("apns-priority", payload.silent() ? "5" : (payload.highPriority() ? "10" : "5"))
                .header("apns-expiration", String.valueOf(Instant.now().plusSeconds(payload.ttlSeconds()).getEpochSecond()))
                .POST(HttpRequest.BodyPublishers.ofString(buildBody(payload), StandardCharsets.UTF_8));
        if (StringUtils.hasText(payload.collapseKey())) {
            builder.header("apns-collapse-id", payload.collapseKey());
        }
        return builder.build();
    }

    private String buildBody(PushMessagePayload payload) throws Exception {
        Map<String, Object> aps = new LinkedHashMap<>();
        if (payload.silent()) {
            aps.put("content-available", 1);
        } else {
            Map<String, String> alert = new LinkedHashMap<>();
            alert.put("title", payload.title());
            alert.put("body", payload.body());
            aps.put("alert", alert);
            if (StringUtils.hasText(properties.getSound())) {
                aps.put("sound", properties.getSound());
            }
        }
        if (payload.badge() != null) {
            aps.put("badge", payload.badge());
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("aps", aps);
        body.put("lucky", payload.data());
        return objectMapper.writeValueAsString(body);
    }

    private String authorizationToken() throws Exception {
        Instant now = Instant.now();
        if (cachedToken != null && cachedTokenTime != null && cachedTokenTime.plus(Duration.ofMinutes(50)).isAfter(now)) {
            return cachedToken;
        }
        synchronized (this) {
            now = Instant.now();
            if (cachedToken != null && cachedTokenTime != null && cachedTokenTime.plus(Duration.ofMinutes(50)).isAfter(now)) {
                return cachedToken;
            }
            JWTClaimsSet claims = new JWTClaimsSet.Builder()
                    .issuer(properties.getTeamId())
                    .issueTime(Date.from(now))
                    .build();
            SignedJWT jwt = new SignedJWT(
                    new JWSHeader.Builder(JWSAlgorithm.ES256).keyID(properties.getKeyId()).build(),
                    claims
            );
            jwt.sign(new ECDSASigner(privateKey()));
            cachedToken = jwt.serialize();
            cachedTokenTime = now;
            return cachedToken;
        }
    }

    private ECPrivateKey privateKey() throws Exception {
        if (privateKey != null) {
            return privateKey;
        }
        synchronized (this) {
            if (privateKey != null) {
                return privateKey;
            }
            String pem = StringUtils.hasText(properties.getAuthKeyContent())
                    ? properties.getAuthKeyContent()
                    : Files.readString(Path.of(properties.getAuthKeyPath()), StandardCharsets.UTF_8);
            String body = pem.replace("\\n", "\n")
                    .replace("-----BEGIN PRIVATE KEY-----", "")
                    .replace("-----END PRIVATE KEY-----", "")
                    .replaceAll("\\s", "");
            byte[] keyBytes = Base64.getDecoder().decode(body);
            privateKey = (ECPrivateKey) KeyFactory.getInstance("EC")
                    .generatePrivate(new PKCS8EncodedKeySpec(keyBytes));
            return privateKey;
        }
    }

    private String resolveTopic() {
        if (StringUtils.hasText(properties.getTopic())) {
            return properties.getTopic();
        }
        if (!StringUtils.hasText(properties.getBundleId())) {
            return null;
        }
        if (channel == PushChannel.APNS_VOIP && !properties.getBundleId().endsWith(".voip")) {
            return properties.getBundleId() + ".voip";
        }
        return properties.getBundleId();
    }

    private String apnsReason(String body) {
        if (!StringUtils.hasText(body)) {
            return "APNS_HTTP_ERROR";
        }
        try {
            JsonNode root = objectMapper.readTree(body);
            return root.path("reason").asText("APNS_HTTP_ERROR");
        } catch (Exception ignored) {
            return "APNS_HTTP_ERROR";
        }
    }

    /**
     * 只认苹果明确要求「停止向该 token 发送」的那几种，其余一律当普通失败。
     *
     * <p>判失效的后果是把设备**永久禁用**（只有用户重新注册才能恢复），所以宁可漏判、不可误判。
     * 苹果《Handling Notification Responses from APNs》只把 {@code BadDeviceToken} 与
     * {@code Unregistered}（含 410）列为该停发的情形。</p>
     *
     * <p><b>{@code DeviceTokenNotForTopic} 曾在此列，是错的</b>：它表示 token 与 apns-topic 不匹配，
     * 而最常见的成因是<b>我们自己的 bundleId 配错了</b>——那会让所有设备统统命中，
     * 一个配置笔误就把整个装机量永久禁死。当成普通失败的话，配置错了只是全量重试失败，
     * 看监控就能发现、改回来即可。</p>
     */
    private boolean isInvalidToken(int status, String reason) {
        return status == 410
                || "BadDeviceToken".equals(reason)
                || "Unregistered".equals(reason);
    }
}
