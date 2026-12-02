package com.xy.lucky.push.notify.channel.sms.provider;

import com.xy.lucky.push.notify.channel.sms.SmsMessage;
import com.xy.lucky.push.notify.channel.sms.SmsProvider;
import com.xy.lucky.push.notify.channel.sms.SmsRuntimeConfig;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 控制台服务商：把正文打到日志——dev/联调无任何服务商凭证时跑通全链路。
 *
 * <p>须显式开启（{@code lucky.im.notify.sms.console.enabled=true}），且路由器只在<b>所有真实服务商
 * 均不可用</b>时才兜底到它（见 SmsRouter），生产环境保持关闭即绝无正文（含验证码）入日志的风险。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ConsoleSmsProvider implements SmsProvider {

    public static final String NAME = "console";

    private final SmsRuntimeConfig config;

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public boolean configured() {
        return config.console().isEnabled();
    }

    @Override
    public void send(SmsMessage message) {
        log.warn("[console 短信服务商] phone={} template={} text={} —— 仅限开发联调,生产须配置真实服务商",
                message.e164Phone(), message.templateCode(), message.text());
    }
}
