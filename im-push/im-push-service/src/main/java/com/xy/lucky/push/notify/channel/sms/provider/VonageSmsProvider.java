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

import java.net.http.HttpRequest;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static com.xy.lucky.push.notify.channel.sms.provider.HttpSmsSupport.expect2xx;
import static com.xy.lucky.push.notify.channel.sms.provider.HttpSmsSupport.formEncode;

/**
 * Vonage（原 Nexmo，国际主流服务商，SMS API api_key/api_secret）。
 *
 * <p>HTTP 200 不代表送达受理——须检查 {@code messages[0].status == "0"}（Vonage 规范）。
 * 号码用去 + 的 E.164 数字（Vonage 的 to 格式）。直接发渲染后的正文。</p>
 */
@Component
public class VonageSmsProvider implements SmsProvider {

    public static final String NAME = "vonage";

    private final SmsRuntimeConfig config;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final HttpSmsSupport.LazyClient client;

    public VonageSmsProvider(SmsRuntimeConfig config) {
        this.config = config;
        this.client = new HttpSmsSupport.LazyClient(config::connectTimeout);
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public boolean configured() {
        SmsChannelProperties.Vonage cfg = config.vonage();
        return StringUtils.hasText(cfg.getApiKey()) && StringUtils.hasText(cfg.getApiSecret());
    }

    @Override
    public void send(SmsMessage message) throws SmsProviderException {
        SmsChannelProperties.Vonage cfg = config.vonage();
        String text = HttpSmsSupport.requireText(message, name());
        HttpRequest httpRequest = HttpSmsSupport
                .request(cfg.getEndpoint() + "/sms/json", config.readTimeout())
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(formEncode(Map.of(
                        "api_key", cfg.getApiKey(),
                        "api_secret", cfg.getApiSecret(),
                        "to", message.e164Phone().replace("+", ""),
                        "from", cfg.getFrom(),
                        "text", text)), StandardCharsets.UTF_8))
                .build();
        String body = expect2xx(client.get(), httpRequest, name());
        try {
            JsonNode first = objectMapper.readTree(body).path("messages").path(0);
            String status = first.path("status").asText();
            if (!"0".equals(status)) {
                throw new SmsProviderException("vonage 拒绝: status=" + status
                        + " " + first.path("error-text").asText());
            }
        } catch (SmsProviderException e) {
            throw e;
        } catch (Exception e) {
            throw new SmsProviderException("vonage 响应解析失败", e);
        }
    }
}
