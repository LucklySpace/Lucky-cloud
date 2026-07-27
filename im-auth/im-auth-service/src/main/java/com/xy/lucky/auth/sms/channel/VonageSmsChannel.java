package com.xy.lucky.auth.sms.channel;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xy.lucky.auth.sms.SmsChannel;
import com.xy.lucky.auth.sms.SmsChannelProperties;
import com.xy.lucky.auth.sms.SmsRuntimeConfig;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static com.xy.lucky.auth.sms.channel.HttpSmsSupport.expect2xx;
import static com.xy.lucky.auth.sms.channel.HttpSmsSupport.formEncode;

/**
 * Vonage（原 Nexmo，国际主流渠道，SMS API api_key/api_secret）。
 *
 * <p>HTTP 200 不代表送达受理——须检查 {@code messages[0].status == "0"}（Vonage 规范）。
 * 号码用去 + 的 E.164 数字（Vonage 的 to 格式）。
 */
@Component
@RequiredArgsConstructor
public class VonageSmsChannel implements SmsChannel {

    private final SmsRuntimeConfig config;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private volatile HttpClient client;

    @Override
    public String name() {
        return "vonage";
    }

    @Override
    public boolean isConfigured() {
        SmsChannelProperties.Vonage cfg = config.vonage();
        return StringUtils.hasText(cfg.getApiKey()) && StringUtils.hasText(cfg.getApiSecret());
    }

    @Override
    public void send(SmsRequest request) throws SmsChannelException {
        SmsChannelProperties.Vonage cfg = config.vonage();
        String text = cfg.getTextTemplate()
                .replace("{code}", request.code())
                .replace("{minutes}", String.valueOf(request.validMinutes()));
        HttpRequest httpRequest = HttpSmsSupport
                .request(cfg.getEndpoint() + "/sms/json", config.readTimeout())
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(formEncode(Map.of(
                        "api_key", cfg.getApiKey(),
                        "api_secret", cfg.getApiSecret(),
                        "to", request.e164Phone().replace("+", ""),
                        "from", cfg.getFrom(),
                        "text", text)), StandardCharsets.UTF_8))
                .build();
        String body = expect2xx(client(), httpRequest, name());
        try {
            JsonNode first = objectMapper.readTree(body).path("messages").path(0);
            String status = first.path("status").asText();
            if (!"0".equals(status)) {
                throw new SmsChannelException("vonage 拒绝: status=" + status
                        + " " + first.path("error-text").asText());
            }
        } catch (SmsChannelException e) {
            throw e;
        } catch (Exception e) {
            throw new SmsChannelException("vonage 响应解析失败", e);
        }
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
