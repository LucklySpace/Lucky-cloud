package com.xy.lucky.push.notify.channel.sms;

import com.xy.lucky.push.notify.ChannelDeliveryResult;
import com.xy.lucky.push.notify.NotificationTarget;
import com.xy.lucky.push.notify.RenderedMessage;
import com.xy.lucky.rpc.api.push.dto.NotificationContext;
import com.xy.lucky.rpc.api.push.enums.NotificationChannel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Duration;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * SMS 渠道受理语义:入 outbox + 落 ACCEPTED 审计;入队失败如实返回 failed;渠道 enabled 取决于服务商配置。
 */
class SmsChannelSenderTest {

    private SmsChannelProperties props;
    private SmsRouter router;
    private SmsOutbox outbox;
    private SmsSendLogRecorder recorder;
    private SmsChannelSender sender;

    @BeforeEach
    void setUp() {
        props = new SmsChannelProperties();
        props.setEnabled(true);
        router = mock(SmsRouter.class);
        when(router.anyProviderConfigured()).thenReturn(true);
        when(router.normalize(any())).thenAnswer(inv -> PhoneNumbers.parse(inv.getArgument(0), "86"));
        outbox = mock(SmsOutbox.class);
        recorder = mock(SmsSendLogRecorder.class);
        sender = new SmsChannelSender(props, router, outbox, recorder);
    }

    private RenderedMessage message(Integer expireSeconds, Map<String, String> context) {
        return new RenderedMessage(null, "验证码 1234", "TEXT", "SECURITY",
                Map.of("code", "1234", "minutes", "5"), "verify.code", context, expireSeconds);
    }

    @Test
    void channelIsSmsAndAcceptsInline() {
        assertThat(sender.channel()).isEqualTo(NotificationChannel.SMS);
        assertThat(sender.acceptInline()).isTrue();
    }

    @Test
    void enqueuesPayloadRecordsAcceptedAndReturnsTaskId() {
        Map<String, String> ctx = Map.of(NotificationContext.SCENE, "LOGIN",
                NotificationContext.DEVICE_ID, "dev-1", NotificationContext.CLIENT_IP, "1.2.3.4");

        ChannelDeliveryResult result = sender.send(NotificationTarget.of("u1", "13800138000"), message(300, ctx));

        assertThat(result.accepted()).isTrue();
        String taskId = result.reason();
        assertThat(taskId).isNotBlank();
        ArgumentCaptor<SmsOutbox.Payload> payload = ArgumentCaptor.forClass(SmsOutbox.Payload.class);
        verify(outbox).enqueue(eq(taskId), payload.capture(), eq(Duration.ofSeconds(300)));
        assertThat(payload.getValue().phone()).isEqualTo("13800138000");
        assertThat(payload.getValue().templateCode()).isEqualTo("verify.code");
        assertThat(payload.getValue().text()).isEqualTo("验证码 1234");
        assertThat(payload.getValue().variables()).containsEntry("code", "1234");
        // 受理审计先于入队(worker 异步回写 SENT 不能抢在受理行之前)
        org.mockito.InOrder order = org.mockito.Mockito.inOrder(recorder, outbox);
        order.verify(recorder).accept(eq(taskId), eq("13800138000"), any(), eq("LOGIN"), eq("dev-1"), eq("1.2.3.4"));
        order.verify(outbox).enqueue(eq(taskId), any(), any());
    }

    @Test
    void defaultsMaxAgeAndSceneWhenCommandOmitsThem() {
        props.getOutbox().setDefaultMaxAge(Duration.ofMinutes(7));

        sender.send(NotificationTarget.of("u1", "13800138000"), message(null, null));

        verify(outbox).enqueue(any(), any(), eq(Duration.ofMinutes(7)));
        // scene 兜底为模板 code,device/ip 缺省 null
        verify(recorder).accept(any(), eq("13800138000"), any(), eq("verify.code"), eq(null), eq(null));
    }

    @Test
    void enqueueFailureIsReportedNotDisguisedAsAcceptedAndAuditGoesDead() {
        org.mockito.Mockito.doThrow(new IllegalStateException("redis down")).when(outbox).enqueue(any(), any(), any());

        ChannelDeliveryResult result = sender.send(NotificationTarget.of("u1", "13800138000"), message(300, null));

        assertThat(result.accepted()).isFalse();
        assertThat(result.reason()).contains("outbox enqueue failed").contains("redis down");
        // 受理行已先落 ACCEPTED,入队失败须回改 DEAD,不留永远 ACCEPTED 的幽灵记录
        verify(recorder).terminal(any(), eq(SmsSendStatus.DEAD), eq(0), eq("enqueue-failed"), any());
    }

    @Test
    void skipsBlankPhoneOrEmptyContent() {
        assertThat(sender.send(NotificationTarget.of("u1", " "), message(300, null)).reason()).isEqualTo("empty phone");
        RenderedMessage empty = new RenderedMessage(null, " ", "TEXT", null, Map.of(), "t", null, null);
        assertThat(sender.send(NotificationTarget.of("u1", "13800138000"), empty).reason()).isEqualTo("empty content");
        verify(outbox, never()).enqueue(any(), any(), any());
    }

    @Test
    void enabledRequiresSwitchAndConfiguredProvider() {
        assertThat(sender.enabled()).isTrue();
        when(router.anyProviderConfigured()).thenReturn(false);
        assertThat(sender.enabled()).isFalse();
        when(router.anyProviderConfigured()).thenReturn(true);
        props.setEnabled(false);
        assertThat(sender.enabled()).isFalse();
    }
}
