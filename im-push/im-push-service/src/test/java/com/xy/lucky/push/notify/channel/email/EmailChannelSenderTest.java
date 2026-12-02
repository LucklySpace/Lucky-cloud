package com.xy.lucky.push.notify.channel.email;

import com.xy.lucky.push.notify.ChannelDeliveryResult;
import com.xy.lucky.push.notify.NotificationTarget;
import com.xy.lucky.push.notify.RenderedMessage;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * EMAIL 渠道：配置来自 EmailRuntimeConfig（yml + im_config 覆盖），每封投递落审计（SENT/FAILED），SMTP 桩件注入。
 */
class EmailChannelSenderTest {

    private final JavaMailSender mailSender = mock(JavaMailSender.class);
    private final EmailSendLogRecorder recorder = mock(EmailSendLogRecorder.class);

    /** DB 覆盖片段（null = 无覆盖，纯 yml）。 */
    @SuppressWarnings("unchecked")
    private static EmailRuntimeConfig runtime(EmailChannelProperties props, String dbJson) {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        HashOperations<String, Object, Object> hash = mock(HashOperations.class);
        when(redis.opsForHash()).thenReturn(hash);
        when(hash.get(any(), eq("notify.email"))).thenReturn(dbJson);
        return new EmailRuntimeConfig(props, redis);
    }

    private EmailChannelSender senderWith(EmailChannelProperties props) {
        return senderWith(props, null);
    }

    private EmailChannelSender senderWith(EmailChannelProperties props, String dbJson) {
        // 覆写 buildSender 注入桩件，避免真连 SMTP。
        return new EmailChannelSender(runtime(props, dbJson), recorder) {
            @Override
            protected JavaMailSender buildSender(EmailRuntimeConfig.Settings settings) {
                return mailSender;
            }
        };
    }

    private EmailChannelProperties enabledProps() {
        EmailChannelProperties props = new EmailChannelProperties();
        props.setEnabled(true);
        props.setHost("smtp.example.com");
        props.setFrom("no-reply@example.com");
        return props;
    }

    @Test
    void disabledWhenSwitchOffOrMissingHostFrom() {
        assertThat(senderWith(new EmailChannelProperties()).enabled()).isFalse();
        EmailChannelProperties noFrom = enabledProps();
        noFrom.setFrom(null);
        assertThat(senderWith(noFrom).enabled()).isFalse();
        assertThat(senderWith(enabledProps()).enabled()).isTrue();
    }

    @Test
    void dbOverrideCanEnableAndReplaceSmtpFields() {
        // yml 关闭且无 host；后台 im_config 打开并给 host/from → 渠道可用（字段级覆盖）
        EmailRuntimeConfig runtime = runtime(new EmailChannelProperties(),
                "{\"enabled\":true,\"host\":\"smtp.db.example\",\"port\":465,\"ssl\":true,\"from\":\"db@example.com\"}");
        EmailRuntimeConfig.Settings s = runtime.resolve();
        assertThat(s.ready()).isTrue();
        assertThat(s.host()).isEqualTo("smtp.db.example");
        assertThat(s.port()).isEqualTo(465);
        assertThat(s.ssl()).isTrue();
        assertThat(s.from()).isEqualTo("db@example.com");
        // 未覆盖字段沿用 yml
        EmailChannelProperties yml = enabledProps();
        yml.setUsername("yml-user");
        assertThat(runtime(yml, "{\"from\":\"db@example.com\"}").resolve().username()).isEqualTo("yml-user");
        // '{}' / 非法 JSON = 纯 yml
        assertThat(runtime(yml, "{}").resolve().from()).isEqualTo("no-reply@example.com");
        assertThat(runtime(yml, "not-json").resolve().from()).isEqualTo("no-reply@example.com");
    }

    @Test
    void sendsHtmlMailReportsAcceptedAndRecordsSent() {
        when(mailSender.createMimeMessage()).thenReturn(new MimeMessage((jakarta.mail.Session) null));
        EmailChannelSender sender = senderWith(enabledProps());

        ChannelDeliveryResult result = sender.send(
                NotificationTarget.of("u1", "user@example.com"),
                new RenderedMessage("主题", "<b>hi</b>", "HTML", "SYSTEM", Map.of(), "verify.code",
                        Map.of("scene", "LOGIN"), null));

        assertThat(result.accepted()).isTrue();
        assertThat(result.reason()).isNotBlank(); // taskId
        verify(mailSender).send(any(MimeMessage.class));
        verify(recorder).record(eq(result.reason()), eq("user@example.com"), eq("verify.code"), eq("LOGIN"),
                eq("主题"), eq(true), eq(null));
    }

    @Test
    void skipsWhenAddressBlank() {
        ChannelDeliveryResult result = senderWith(enabledProps())
                .send(NotificationTarget.of("u1", " "),
                        new RenderedMessage("s", "b", "TEXT", "SYSTEM", Map.of()));
        assertThat(result.accepted()).isFalse();
        assertThat(result.reason()).isEqualTo("empty email");
    }

    @Test
    void mapsMailExceptionToFailedAndRecordsFailure() {
        when(mailSender.createMimeMessage()).thenReturn(new MimeMessage((jakarta.mail.Session) null));
        doThrow(new org.springframework.mail.MailSendException("boom")).when(mailSender).send(any(MimeMessage.class));

        ChannelDeliveryResult result = senderWith(enabledProps())
                .send(NotificationTarget.of("u1", "user@example.com"),
                        new RenderedMessage("s", "b", "TEXT", "SYSTEM", Map.of()));

        assertThat(result.accepted()).isFalse();
        assertThat(result.reason()).contains("boom");
        verify(recorder).record(any(), eq("user@example.com"), any(), any(), eq("s"), eq(false), any());
    }

    @Test
    void realSenderBuilderAppliesSslPortAndAuthFlag() {
        EmailChannelProperties props = enabledProps();
        props.setSsl(true);
        props.setPort(465);
        EmailChannelSender sender = new EmailChannelSender(runtime(props, null), recorder);
        JavaMailSender built = sender.buildSender(runtime(props, null).resolve());
        assertThat(built).isInstanceOf(JavaMailSenderImpl.class);
        JavaMailSenderImpl impl = (JavaMailSenderImpl) built;
        assertThat(impl.getPort()).isEqualTo(465);
        assertThat(impl.getJavaMailProperties().getProperty("mail.smtp.ssl.enable")).isEqualTo("true");
        // 无用户名 → 不启用 SMTP AUTH（免鉴权中继）
        assertThat(impl.getJavaMailProperties().getProperty("mail.smtp.auth")).isEqualTo("false");
    }

    @Test
    void maskAndHashEmail() {
        assertThat(EmailSendLogRecorder.maskEmail("alice@example.com")).isEqualTo("a***e@example.com");
        assertThat(EmailSendLogRecorder.maskEmail("ab@example.com")).isEqualTo("**@example.com");
        assertThat(EmailSendLogRecorder.maskEmail("bad")).isEqualTo("***");
        assertThat(EmailSendLogRecorder.normalize("  Alice@Example.COM ")).isEqualTo("alice@example.com");
        assertThat(EmailSendLogRecorder.sha256Hex("alice@example.com")).hasSize(64);
    }
}
