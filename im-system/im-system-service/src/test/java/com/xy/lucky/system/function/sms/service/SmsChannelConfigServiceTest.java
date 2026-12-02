package com.xy.lucky.system.function.sms.service;

import com.xy.lucky.general.exception.BusinessException;
import com.xy.lucky.rpc.api.push.dto.SmsChannelStatus;
import com.xy.lucky.system.function.imconfig.dto.ImConfigRequest;
import com.xy.lucky.system.function.imconfig.dto.ImConfigVo;
import com.xy.lucky.system.function.imconfig.service.ImConfigAdminService;
import com.xy.lucky.system.function.notify.NotificationAdminClient;
import com.xy.lucky.system.function.sms.dto.SmsChannelConfigDto;
import com.xy.lucky.system.function.sms.dto.SmsChannelConfigDto.Config;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 短信渠道结构化配置：密钥 write-only（回显掩码/留空沿用）、路由校验、im-push 状态不可用降级、落库形状与 im-push 契约一致。
 */
class SmsChannelConfigServiceTest {

    private ImConfigAdminService imConfig;
    private NotificationAdminClient client;
    private SmsChannelConfigService service;

    private static final String STORED = """
            {"defaultCountryCode":"86","routes":{"domestic":["aliyun"],"international":["twilio"]},
             "aliyun":{"accessKeyId":"AK","accessKeySecret":"SK-OLD","signName":"Lucky","templates":{"verify.code":"SMS_1"}},
             "twilio":{"accountSid":"AC","authToken":"TOKEN-OLD","from":"+15005550006"}}
            """;

    @BeforeEach
    void setUp() {
        imConfig = mock(ImConfigAdminService.class);
        client = mock(NotificationAdminClient.class);
        when(client.smsStatus()).thenReturn(Optional.empty());
        when(imConfig.list()).thenReturn(List.of(new ImConfigVo(1L, "sms.channels", "短信渠道配置", STORED,
                "json", "SERVER", true, "", null)));
        service = new SmsChannelConfigService(imConfig, client);
    }

    @Test
    void viewMasksSecretsAndFallsBackWhenPushUnavailable() {
        SmsChannelConfigDto.View view = service.view();
        assertThat(view.statusAvailable()).isFalse();
        assertThat(view.status()).isNull();
        assertThat(view.knownProviders()).contains("aliyun", "tencent", "twilio", "vonage", "generic-http", "console");
        assertThat(view.config().getAliyun().getAccessKeySecret()).isEqualTo(SmsChannelConfigDto.SECRET_MASK);
        assertThat(view.config().getAliyun().getAccessKeyId()).isEqualTo("AK");
        assertThat(view.config().getTwilio().getAuthToken()).isEqualTo(SmsChannelConfigDto.SECRET_MASK);
        assertThat(view.config().getTencent()).isNull();
    }

    @Test
    void viewUsesLiveProviderRegistryWhenPushOnline() {
        SmsChannelStatus status = new SmsChannelStatus();
        status.setEnabled(true);
        status.setProviders(List.of(new SmsChannelStatus.Provider("aliyun", true), new SmsChannelStatus.Provider("console", false)));
        when(client.smsStatus()).thenReturn(Optional.of(status));

        SmsChannelConfigDto.View view = service.view();
        assertThat(view.statusAvailable()).isTrue();
        assertThat(view.knownProviders()).containsExactly("aliyun", "console");
    }

    @Test
    void saveKeepsStoredSecretWhenBlankOrMaskedAndWritesPushShapedJson() {
        Config incoming = new Config();
        incoming.setDefaultCountryCode("86");
        SmsChannelConfigDto.Routes routes = new SmsChannelConfigDto.Routes();
        routes.setDomestic(List.of("aliyun", "tencent"));
        incoming.setRoutes(routes);
        SmsChannelConfigDto.Aliyun aliyun = new SmsChannelConfigDto.Aliyun();
        aliyun.setAccessKeyId("AK2");
        aliyun.setAccessKeySecret(SmsChannelConfigDto.SECRET_MASK); // 掩码 → 沿用 SK-OLD
        aliyun.setSignName("Lucky");
        aliyun.setTemplates(Map.of("verify.code", "SMS_2"));
        incoming.setAliyun(aliyun);
        SmsChannelConfigDto.Twilio twilio = new SmsChannelConfigDto.Twilio();
        twilio.setAccountSid("AC");
        twilio.setAuthToken("");                                   // 留空 → 沿用 TOKEN-OLD
        incoming.setTwilio(twilio);
        SmsChannelConfigDto.GenericHttp gw = new SmsChannelConfigDto.GenericHttp();
        gw.setEndpoint("https://gw");
        gw.setApiKey("NEW-KEY");                                  // 非空 → 覆盖
        incoming.setGenericHttp(gw);

        service.save(incoming);

        ArgumentCaptor<ImConfigRequest> captor = ArgumentCaptor.forClass(ImConfigRequest.class);
        verify(imConfig).update(captor.capture());
        assertThat(captor.getValue().configKey()).isEqualTo("sms.channels");
        String json = captor.getValue().configValue();
        assertThat(json).contains("\"accessKeySecret\":\"SK-OLD\"")
                .contains("\"authToken\":\"TOKEN-OLD\"")
                .contains("\"apiKey\":\"NEW-KEY\"")
                .contains("\"genericHttp\"")            // 与 im-push DbOverride 字段名一致
                .contains("\"templates\":{\"verify.code\":\"SMS_2\"}")
                .doesNotContain(SmsChannelConfigDto.SECRET_MASK);
    }

    @Test
    void saveRejectsUnknownOrConsoleInRoutesAndBadCountryCode() {
        Config bad = new Config();
        SmsChannelConfigDto.Routes routes = new SmsChannelConfigDto.Routes();
        routes.setDomestic(List.of("aliyun", "zhenzi"));
        bad.setRoutes(routes);
        assertThatThrownBy(() -> service.save(bad)).isInstanceOf(BusinessException.class).hasMessageContaining("未知服务商");

        routes.setDomestic(List.of("console"));
        assertThatThrownBy(() -> service.save(bad)).isInstanceOf(BusinessException.class).hasMessageContaining("console");

        Config cc = new Config();
        cc.setDefaultCountryCode("+86");
        assertThatThrownBy(() -> service.save(cc)).isInstanceOf(BusinessException.class).hasMessageContaining("国家码");

        Config tencent = new Config();
        SmsChannelConfigDto.Tencent t = new SmsChannelConfigDto.Tencent();
        SmsChannelConfigDto.TencentTemplate tpl = new SmsChannelConfigDto.TencentTemplate();
        tpl.setId("123");
        t.setTemplates(Map.of("verify.code", tpl));
        tencent.setTencent(t);
        assertThatThrownBy(() -> service.save(tencent)).isInstanceOf(BusinessException.class).hasMessageContaining("params");
    }

    @Test
    void unparsableStoredJsonIsTreatedAsEmpty() {
        when(imConfig.list()).thenReturn(List.of(new ImConfigVo(1L, "sms.channels", "x", "{\"aliyun\":\"oops\"", "json",
                "SERVER", true, "", null)));
        assertThat(service.view().config().getAliyun()).isNull();
    }

    /** SmsAdminService.hash 同样在 eq(condition, …) 里先求值：无手机号过滤时必须 null 安全（此前分页直接 500）。 */
    @Test
    void recordsPhoneHashIsNullSafe() {
        assertThat(SmsAdminService.hash(null)).isNull();
        assertThat(SmsAdminService.hash("13800138000")).hasSize(64);
    }
}
