package com.xy.lucky.auth.sms.channel;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xy.lucky.auth.sms.SmsChannel;
import com.xy.lucky.auth.sms.SmsChannelProperties;
import com.xy.lucky.auth.sms.SmsRuntimeConfig;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

import static com.xy.lucky.auth.sms.channel.HttpSmsSupport.expect2xx;
import static com.xy.lucky.auth.sms.channel.HttpSmsSupport.hmacSha256;
import static com.xy.lucky.auth.sms.channel.HttpSmsSupport.sha256Hex;
import static com.xy.lucky.auth.sms.channel.HttpSmsSupport.toHex;

/**
 * 腾讯云短信（SendSms 2021-01-11，TC3-HMAC-SHA256 签名）。国内主流渠道。
 *
 * <p>TC3 签名为腾讯云公开规范（CanonicalRequest → StringToSign → 派生密钥三级 HMAC）；
 * {@link #authorization} 为纯函数供单测锁定。号码用 E.164（腾讯云要求 +86 前缀），
 * 模板参数序固定 [验证码, 有效分钟]。HTTP 200 但 {@code Response.Error} 或
 * {@code SendStatusSet[0].Code != "Ok"} 均视为服务商拒绝。
 */
@Component
@RequiredArgsConstructor
public class TencentSmsChannel implements SmsChannel {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(ZoneOffset.UTC);

    private final SmsRuntimeConfig config;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private volatile HttpClient client;

    @Override
    public String name() {
        return "tencent";
    }

    @Override
    public boolean isConfigured() {
        SmsChannelProperties.Tencent cfg = config.tencent();
        return StringUtils.hasText(cfg.getSecretId())
                && StringUtils.hasText(cfg.getSecretKey())
                && StringUtils.hasText(cfg.getSdkAppId())
                && StringUtils.hasText(cfg.getSignName())
                && StringUtils.hasText(cfg.getTemplateId());
    }

    @Override
    public void send(SmsRequest request) throws SmsChannelException {
        SmsChannelProperties.Tencent cfg = config.tencent();
        String payload;
        try {
            payload = objectMapper.writeValueAsString(Map.of(
                    "PhoneNumberSet", List.of(request.e164Phone()),
                    "SmsSdkAppId", cfg.getSdkAppId(),
                    "SignName", cfg.getSignName(),
                    "TemplateId", cfg.getTemplateId(),
                    "TemplateParamSet", List.of(request.code(), String.valueOf(request.validMinutes()))));
        } catch (Exception e) {
            throw new SmsChannelException("tencent 请求序列化失败", e);
        }

        long timestamp = Instant.now().getEpochSecond();
        String host = URI.create(cfg.getEndpoint()).getHost();
        String auth = authorization(cfg.getSecretId(), cfg.getSecretKey(), host, payload, timestamp);

        HttpRequest httpRequest = HttpSmsSupport.request(cfg.getEndpoint(), config.readTimeout())
                .header("Content-Type", "application/json; charset=utf-8")
                .header("Authorization", auth)
                .header("X-TC-Action", "SendSms")
                .header("X-TC-Version", "2021-01-11")
                .header("X-TC-Timestamp", String.valueOf(timestamp))
                .header("X-TC-Region", cfg.getRegion())
                .POST(HttpRequest.BodyPublishers.ofString(payload, StandardCharsets.UTF_8))
                .build();
        String body = expect2xx(client(), httpRequest, name());
        try {
            JsonNode resp = objectMapper.readTree(body).path("Response");
            if (resp.has("Error")) {
                throw new SmsChannelException("tencent 拒绝: " + resp.path("Error").path("Code").asText()
                        + " " + resp.path("Error").path("Message").asText());
            }
            String code = resp.path("SendStatusSet").path(0).path("Code").asText();
            if (!"Ok".equals(code)) {
                throw new SmsChannelException("tencent 发送未成功: " + code);
            }
        } catch (SmsChannelException e) {
            throw e;
        } catch (Exception e) {
            throw new SmsChannelException("tencent 响应解析失败", e);
        }
    }

    /** TC3-HMAC-SHA256 Authorization 头（腾讯云公开规范）。纯函数，供单测。 */
    static String authorization(String secretId, String secretKey, String host, String payload, long timestamp) {
        String date = DATE_FMT.format(Instant.ofEpochSecond(timestamp));
        String canonicalRequest = "POST\n/\n\n"
                + "content-type:application/json; charset=utf-8\n"
                + "host:" + host + "\n\n"
                + "content-type;host\n"
                + sha256Hex(payload);
        String credentialScope = date + "/sms/tc3_request";
        String stringToSign = "TC3-HMAC-SHA256\n" + timestamp + "\n" + credentialScope + "\n"
                + sha256Hex(canonicalRequest);
        byte[] secretDate = hmacSha256(("TC3" + secretKey).getBytes(StandardCharsets.UTF_8), date);
        byte[] secretService = hmacSha256(secretDate, "sms");
        byte[] secretSigning = hmacSha256(secretService, "tc3_request");
        String signature = toHex(hmacSha256(secretSigning, stringToSign));
        return "TC3-HMAC-SHA256 Credential=" + secretId + "/" + credentialScope
                + ", SignedHeaders=content-type;host, Signature=" + signature;
    }

    private HttpClient client() {
        HttpClient c = client;
        if (c == null) {
            synchronized (this) {
                if (client == null) {
                    client = HttpSmsSupport.newClient(config.connectTimeout());
                }
                c = client;
            }
        }
        return c;
    }
}
