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
import java.util.LinkedHashMap;
import java.util.Map;

import static com.xy.lucky.push.notify.channel.sms.provider.HttpSmsSupport.expect2xx;
import static com.xy.lucky.push.notify.channel.sms.provider.HttpSmsSupport.formEncode;

/**
 * 通用 HTTP 短信网关：向可配置 {@code endpoint} POST 一个 {@code application/x-www-form-urlencoded} 表单，
 * 字段名可配（{@code phoneField}/{@code textField}），{@code apiKey} 走 {@code Authorization: Bearer}。
 *
 * <p>覆盖绝大多数「一个网关地址 + 一把 key」的自建/三方短信网关。只认 2xx 为受理成功；
 * 需入路由链才会被使用（默认链不含它）。</p>
 */
@Component
public class GenericHttpSmsProvider implements SmsProvider {

    public static final String NAME = "generic-http";

    private final SmsRuntimeConfig config;
    private final HttpSmsSupport.LazyClient client;

    public GenericHttpSmsProvider(SmsRuntimeConfig config) {
        this.config = config;
        this.client = new HttpSmsSupport.LazyClient(config::connectTimeout);
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public boolean configured() {
        return StringUtils.hasText(config.genericHttp().getEndpoint());
    }

    @Override
    public void send(SmsMessage message) throws SmsProviderException {
        SmsChannelProperties.GenericHttp cfg = config.genericHttp();
        String text = HttpSmsSupport.requireText(message, name());
        Map<String, String> form = new LinkedHashMap<>();
        form.put(cfg.getPhoneField(), message.e164Phone());
        form.put(cfg.getTextField(), text);
        HttpRequest.Builder builder = HttpSmsSupport.request(cfg.getEndpoint(), config.readTimeout())
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(formEncode(form), StandardCharsets.UTF_8));
        if (StringUtils.hasText(cfg.getApiKey())) {
            builder.header("Authorization", "Bearer " + cfg.getApiKey());
        }
        expect2xx(client.get(), builder.build(), name());
    }
}
