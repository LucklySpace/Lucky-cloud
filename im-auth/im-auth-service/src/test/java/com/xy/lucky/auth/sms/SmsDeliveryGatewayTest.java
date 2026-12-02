package com.xy.lucky.auth.sms;

import com.xy.lucky.auth.config.SmsCodeProperties;
import com.xy.lucky.rpc.api.push.NotificationRpcService;
import com.xy.lucky.rpc.api.push.dto.NotificationContext;
import com.xy.lucky.rpc.api.push.dto.NotificationSendCommand;
import com.xy.lucky.rpc.api.push.dto.NotificationSendResult;
import com.xy.lucky.rpc.api.push.enums.NotificationChannel;
import com.xy.lucky.rpc.api.push.enums.PushCategory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 委托 im-push 通知中心的契约:命令形状(模板/渠道/变量/时效/上下文/幂等键)与受理结果判定。
 */
class SmsDeliveryGatewayTest {

    private NotificationRpcService rpc;
    private SmsDeliveryGateway gateway;

    @BeforeEach
    void setUp() {
        rpc = mock(NotificationRpcService.class);
        gateway = new SmsDeliveryGateway(new SmsCodeProperties());
        ReflectionTestUtils.setField(gateway, "notificationRpcService", rpc);
    }

    private static NotificationSendResult result(boolean accepted, boolean duplicated) {
        NotificationSendResult r = new NotificationSendResult();
        r.setAccepted(accepted);
        r.setDuplicated(duplicated);
        return r;
    }

    @Test
    void buildsVerifyCodeSmsCommandWithVariablesExpiryContextAndIdempotencyKey() throws Exception {
        when(rpc.send(any())).thenReturn(result(true, false));

        String requestId = gateway.deliverCode("13800138000", "482913", Duration.ofMinutes(5), "dev-1", "10.0.0.1");

        ArgumentCaptor<NotificationSendCommand> captor = ArgumentCaptor.forClass(NotificationSendCommand.class);
        verify(rpc).send(captor.capture());
        NotificationSendCommand cmd = captor.getValue();
        assertThat(cmd.getTemplateCode()).isEqualTo("verify.code");
        assertThat(cmd.getChannels()).containsExactly(NotificationChannel.SMS);
        assertThat(cmd.getRecipients()).hasSize(1);
        assertThat(cmd.getRecipients().get(0).getPhone()).isEqualTo("13800138000");
        assertThat(cmd.getVariables()).containsEntry("code", "482913").containsEntry("minutes", "5");
        assertThat(cmd.getCategory()).isEqualTo(PushCategory.SECURITY);
        assertThat(cmd.getExpireSeconds()).isEqualTo(300);
        assertThat(cmd.getIdempotencyKey()).isEqualTo(requestId).startsWith("auth:sms:");
        assertThat(cmd.getContext())
                .containsEntry(NotificationContext.SCENE, "LOGIN")
                .containsEntry(NotificationContext.DEVICE_ID, "dev-1")
                .containsEntry(NotificationContext.CLIENT_IP, "10.0.0.1");
    }

    @Test
    void eachCallUsesFreshIdempotencyKey() throws Exception {
        when(rpc.send(any())).thenReturn(result(true, false));
        String a = gateway.deliverCode("13800138000", "1", Duration.ofMinutes(5), null, null);
        String b = gateway.deliverCode("13800138000", "2", Duration.ofMinutes(5), null, null);
        assertThat(a).isNotEqualTo(b);
    }

    @Test
    void duplicatedResultCountsAsAccepted() throws Exception {
        // Dubbo 超时重试且首次已受理:短信不会重复,不应让用户看到失败
        when(rpc.send(any())).thenReturn(result(false, true));
        assertThat(gateway.deliverCode("13800138000", "1", Duration.ofMinutes(5), null, null)).isNotBlank();
    }

    @Test
    void notAcceptedOrRpcFailureThrows() {
        NotificationSendResult rejected = result(false, false);
        NotificationSendResult.ChannelResult ch = new NotificationSendResult.ChannelResult(NotificationChannel.SMS);
        ch.setSkipped(1);
        ch.setReason("channel disabled");
        rejected.getChannels().add(ch);
        when(rpc.send(any())).thenReturn(rejected);
        assertThatThrownBy(() -> gateway.deliverCode("13800138000", "1", Duration.ofMinutes(5), null, null))
                .isInstanceOf(SmsDeliveryException.class)
                .hasMessageContaining("channel disabled");

        when(rpc.send(any())).thenReturn(null);
        assertThatThrownBy(() -> gateway.deliverCode("13800138000", "1", Duration.ofMinutes(5), null, null))
                .isInstanceOf(SmsDeliveryException.class);

        when(rpc.send(any())).thenThrow(new RuntimeException("no provider available"));
        assertThatThrownBy(() -> gateway.deliverCode("13800138000", "1", Duration.ofMinutes(5), null, null))
                .isInstanceOf(SmsDeliveryException.class)
                .hasMessageContaining("no provider available");
    }
}
