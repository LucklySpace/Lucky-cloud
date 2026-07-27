package com.xy.lucky.auth.sms.channel;

import com.xy.lucky.auth.sms.SmsChannel;
import com.xy.lucky.auth.sms.SmsRuntimeConfig;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 控制台渠道：不真发短信，把验证码打到日志——dev/联调无任何服务商凭证时跑通全链路。
 *
 * <p>须显式开启（{@code lucky.im.sms.console.enabled=true}），且路由器只在<b>所有真实渠道
 * 均不可用</b>时才兜底到它（见 SmsChannelRouter），生产环境保持关闭即绝无验证码入日志的风险。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ConsoleSmsChannel implements SmsChannel {

    private final SmsRuntimeConfig config;

    @Override
    public String name() {
        return "console";
    }

    @Override
    public boolean isConfigured() {
        return config.console().isEnabled();
    }

    @Override
    public void send(SmsRequest request) {
        log.warn("[console 短信渠道] phone={}, code={}, valid={}min —— 仅限开发联调,生产须配置真实渠道",
                request.e164Phone(), request.code(), request.validMinutes());
    }
}
