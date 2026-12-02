package com.xy.lucky.push.notify.channel.sms.provider;

import com.xy.lucky.push.notify.channel.sms.SmsChannelProperties;
import com.xy.lucky.push.notify.channel.sms.SmsMessage;
import com.xy.lucky.push.notify.channel.sms.SmsProvider;
import com.xy.lucky.push.notify.channel.sms.SmsProviderException;
import com.xy.lucky.push.notify.channel.sms.SmsRuntimeConfig;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpRequest;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.xy.lucky.push.notify.channel.sms.provider.HttpSmsSupport.expect2xx;
import static com.xy.lucky.push.notify.channel.sms.provider.HttpSmsSupport.hmacSha256;
import static com.xy.lucky.push.notify.channel.sms.provider.HttpSmsSupport.sha256Hex;
import static com.xy.lucky.push.notify.channel.sms.provider.HttpSmsSupport.toHex;

/**
 * 腾讯云短信（SendSms 2021-01-11，TC3-HMAC-SHA256 签名）。国内主流服务商。
 *
 * <p>TC3 签名为腾讯云公开规范（CanonicalRequest → StringToSign → 派生密钥三级 HMAC）；
 * {@link #authorization} 为纯函数供单测锁定。号码用 E.164（腾讯云要求 +86 前缀）。
 *
 * <p>腾讯云模板参数按<b>位置</b>（{1}{2}…）：通知模板 code 经 {@code tencent.templates} 映射为
 * {模板 ID, 变量名顺序}，按序从通知变量取值组 {@code TemplateParamSet}。缺映射/缺变量视为确定性失败。
 * HTTP 200 但 {@code Response.Error} 或 {@code SendStatusSet[0].Code != "Ok"} 均视为服务商拒绝。</p>
 */
@Component
public class TencentSmsProvider implements SmsProvider {

    public static final String NAME = "tencent";

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(ZoneOffset.UTC);

    private final SmsRuntimeConfig config;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final HttpSmsSupport.LazyClient client;

    public TencentSmsProvider(SmsRuntimeConfig config) {
        this.config = config;
        this.client = new HttpSmsSupport.LazyClient(config::connectTimeout);
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public boolean configured() {
        SmsChannelProperties.Tencent cfg = config.tencent();
        return StringUtils.hasText(cfg.getSecretId())
                && StringUtils.hasText(cfg.getSecretKey())
                && StringUtils.hasText(cfg.getSdkAppId())
                && StringUtils.hasText(cfg.getSignName())
                && cfg.getTemplates().values().stream().anyMatch(t -> t != null && StringUtils.hasText(t.getId()));
    }

    @Override
    public void send(SmsMessage message) throws SmsProviderException {
        SmsChannelProperties.Tencent cfg = config.tencent();
        SmsChannelProperties.Tencent.Template template = cfg.getTemplates().get(message.templateCode());
        if (template == null || !StringUtils.hasText(template.getId())) {
            throw new SmsProviderException("tencent 未配置模板映射: " + message.templateCode(), null, true);
        }
        List<String> paramSet = templateParams(template.getParams(), message.variables());

        String payload;
        try {
            payload = objectMapper.writeValueAsString(Map.of(
                    "PhoneNumberSet", List.of(message.e164Phone()),
                    "SmsSdkAppId", cfg.getSdkAppId(),
                    "SignName", cfg.getSignName(),
                    "TemplateId", template.getId(),
                    "TemplateParamSet", paramSet));
        } catch (Exception e) {
            throw new SmsProviderException("tencent 请求序列化失败", e);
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
        String body = expect2xx(client.get(), httpRequest, name());
        try {
            JsonNode resp = objectMapper.readTree(body).path("Response");
            if (resp.has("Error")) {
                throw new SmsProviderException("tencent 拒绝: " + resp.path("Error").path("Code").asText()
                        + " " + resp.path("Error").path("Message").asText());
            }
            String code = resp.path("SendStatusSet").path(0).path("Code").asText();
            if (!"Ok".equals(code)) {
                throw new SmsProviderException("tencent 发送未成功: " + code);
            }
        } catch (SmsProviderException e) {
            throw e;
        } catch (Exception e) {
            throw new SmsProviderException("tencent 响应解析失败", e);
        }
    }

    /** 按配置的变量名顺序从通知变量取值；缺变量为确定性失败（模板参数缺位腾讯必拒）。纯函数供单测。 */
    static List<String> templateParams(List<String> paramNames, Map<String, String> variables)
            throws SmsProviderException {
        List<String> names = paramNames == null ? List.of() : paramNames;
        List<String> values = new ArrayList<>(names.size());
        for (String name : names) {
            String value = variables.get(name);
            if (value == null) {
                throw new SmsProviderException("tencent 模板参数缺失变量: " + name, null, true);
            }
            values.add(value);
        }
        return values;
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
}
