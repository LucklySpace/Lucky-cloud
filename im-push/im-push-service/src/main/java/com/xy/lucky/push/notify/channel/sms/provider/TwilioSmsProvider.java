package com.xy.lucky.push.notify.channel.sms.provider;

import com.xy.lucky.push.notify.channel.sms.SmsChannelProperties;
import com.xy.lucky.push.notify.channel.sms.SmsMessage;
import com.xy.lucky.push.notify.channel.sms.SmsProvider;
import com.xy.lucky.push.notify.channel.sms.SmsProviderException;
import com.xy.lucky.push.notify.channel.sms.SmsRuntimeConfig;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.net.http.HttpRequest;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

import static com.xy.lucky.push.notify.channel.sms.provider.HttpSmsSupport.expect2xx;
import static com.xy.lucky.push.notify.channel.sms.provider.HttpSmsSupport.formEncode;

/**
 * Twilio（国际主流服务商，Messages REST API + Basic Auth）。
 *
 * <p>国际短信无国内的「签名+模板」审核体系，直接发渲染后的正文。号码用 E.164。2xx（201 Created）即受理成功。</p>
 */
@Component
public class TwilioSmsProvider implements SmsProvider {

    public static final String NAME = "twilio";

    private final SmsRuntimeConfig config;
    private final HttpSmsSupport.LazyClient client;

    public TwilioSmsProvider(SmsRuntimeConfig config) {
        this.config = config;
        this.client = new HttpSmsSupport.LazyClient(config::connectTimeout);
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public boolean configured() {
        SmsChannelProperties.Twilio cfg = config.twilio();
        return StringUtils.hasText(cfg.getAccountSid())
                && StringUtils.hasText(cfg.getAuthToken())
                && StringUtils.hasText(cfg.getFrom());
    }

    @Override
    public void send(SmsMessage message) throws SmsProviderException {
        SmsChannelProperties.Twilio cfg = config.twilio();
        String text = HttpSmsSupport.requireText(message, name());
        String basic = Base64.getEncoder().encodeToString(
                (cfg.getAccountSid() + ":" + cfg.getAuthToken()).getBytes(StandardCharsets.UTF_8));
        HttpRequest httpRequest = HttpSmsSupport
                .request(cfg.getEndpoint() + "/2010-04-01/Accounts/" + cfg.getAccountSid() + "/Messages.json",
                        config.readTimeout())
                .header("Authorization", "Basic " + basic)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(formEncode(Map.of(
                        "To", message.e164Phone(),
                        "From", cfg.getFrom(),
                        "Body", text)), StandardCharsets.UTF_8))
                .build();
        expect2xx(client.get(), httpRequest, name());
    }
}
