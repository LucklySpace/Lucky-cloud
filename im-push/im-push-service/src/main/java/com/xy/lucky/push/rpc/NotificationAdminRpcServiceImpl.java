package com.xy.lucky.push.rpc;

import com.xy.lucky.push.notify.channel.email.EmailRuntimeConfig;
import com.xy.lucky.push.notify.channel.sms.SmsChannelProperties;
import com.xy.lucky.push.notify.channel.sms.SmsOutbox;
import com.xy.lucky.push.notify.channel.sms.SmsProvider;
import com.xy.lucky.push.notify.channel.sms.SmsRuntimeConfig;
import com.xy.lucky.rpc.api.push.NotificationAdminRpcService;
import com.xy.lucky.rpc.api.push.dto.EmailChannelStatus;
import com.xy.lucky.rpc.api.push.dto.SmsChannelStatus;
import lombok.RequiredArgsConstructor;
import org.apache.dubbo.config.annotation.DubboService;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * 通知中心管理面只读出口：把 yml + im_config 合并后的<b>真实生效</b>状态给 im-system 后台，不含任何凭证。
 * 位于 {@code push.rpc} 包（@EnableDubbo 只扫此包）。
 */
@DubboService
@RequiredArgsConstructor
public class NotificationAdminRpcServiceImpl implements NotificationAdminRpcService {

    private final SmsChannelProperties smsProperties;
    private final SmsRuntimeConfig smsRuntimeConfig;
    private final List<SmsProvider> smsProviders;
    private final SmsOutbox smsOutbox;
    private final EmailRuntimeConfig emailRuntimeConfig;

    @Override
    public SmsChannelStatus smsChannelStatus() {
        SmsChannelStatus status = new SmsChannelStatus();
        status.setEnabled(smsProperties.isEnabled());
        status.setDefaultCountryCode(smsRuntimeConfig.defaultCountryCode());
        status.setDomesticRoute(new ArrayList<>(smsRuntimeConfig.domesticRoute()));
        status.setInternationalRoute(new ArrayList<>(smsRuntimeConfig.internationalRoute()));
        List<SmsChannelStatus.Provider> providers = new ArrayList<>();
        for (SmsProvider provider : smsProviders) {
            providers.add(new SmsChannelStatus.Provider(provider.name(), provider.configured()));
        }
        status.setProviders(providers);
        status.setOutboxPending(smsProperties.isEnabled() ? smsOutbox.pendingCount() : 0);
        return status;
    }

    @Override
    public EmailChannelStatus emailChannelStatus() {
        EmailRuntimeConfig.Settings s = emailRuntimeConfig.resolve();
        EmailChannelStatus status = new EmailChannelStatus();
        status.setEnabled(s.enabled());
        status.setReady(s.ready());
        status.setHost(s.host());
        status.setPort(s.port());
        status.setSsl(s.ssl());
        status.setFrom(s.from());
        status.setUsername(s.username());
        status.setPasswordSet(StringUtils.hasText(s.password()));
        return status;
    }
}
