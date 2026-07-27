package com.xy.lucky.auth.sms.channel;

import com.xy.lucky.auth.sms.SmsChannel;
import com.xy.lucky.auth.sms.SmsChannelProperties;
import com.xy.lucky.auth.sms.SmsRuntimeConfig;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

import static com.xy.lucky.auth.sms.channel.HttpSmsSupport.expect2xx;
import static com.xy.lucky.auth.sms.channel.HttpSmsSupport.formEncode;

/**
 * Twilio（国际主流渠道，Messages REST API + Basic Auth）。
 *
 * <p>国际短信无国内的「签名+模板」审核体系，直接发文本；文案经 {@code textTemplate} 配置，
 * 占位符 {@code {code}} / {@code {minutes}}。号码用 E.164。2xx（201 Created）即受理成功。
 */
@Component
@RequiredArgsConstructor
public class TwilioSmsChannel implements SmsChannel {

    private final SmsRuntimeConfig config;
    private volatile HttpClient client;

    @Override
    public String name() {
        return "twilio";
    }

    @Override
    public boolean isConfigured() {
        SmsChannelProperties.Twilio cfg = config.twilio();
        return StringUtils.hasText(cfg.getAccountSid())
                && StringUtils.hasText(cfg.getAuthToken())
                && StringUtils.hasText(cfg.getFrom());
    }

    @Override
    public void send(SmsRequest request) throws SmsChannelException {
        SmsChannelProperties.Twilio cfg = config.twilio();
        String text = cfg.getTextTemplate()
                .replace("{code}", request.code())
                .replace("{minutes}", String.valueOf(request.validMinutes()));
        String basic = Base64.getEncoder().encodeToString(
                (cfg.getAccountSid() + ":" + cfg.getAuthToken()).getBytes(StandardCharsets.UTF_8));
        HttpRequest httpRequest = HttpSmsSupport
                .request(cfg.getEndpoint() + "/2010-04-01/Accounts/" + cfg.getAccountSid() + "/Messages.json",
                        config.readTimeout())
                .header("Authorization", "Basic " + basic)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(formEncode(Map.of(
                        "To", request.e164Phone(),
                        "From", cfg.getFrom(),
                        "Body", text)), StandardCharsets.UTF_8))
                .build();
        expect2xx(client(), httpRequest, name());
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
