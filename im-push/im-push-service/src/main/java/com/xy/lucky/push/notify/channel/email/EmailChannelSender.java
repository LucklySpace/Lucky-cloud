package com.xy.lucky.push.notify.channel.email;

import com.xy.lucky.push.notify.ChannelDeliveryResult;
import com.xy.lucky.push.notify.NotificationChannelSender;
import com.xy.lucky.push.notify.NotificationTarget;
import com.xy.lucky.push.notify.RenderedMessage;
import com.xy.lucky.rpc.api.push.dto.NotificationContext;
import com.xy.lucky.rpc.api.push.enums.NotificationChannel;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.Properties;
import java.util.UUID;

/**
 * EMAIL 渠道：SMTP 发信。配置取自 {@link EmailRuntimeConfig}（im-system 后台 im_config {@code notify.email}
 * 覆盖 + yml 兜底，热更后下一封即生效）；每封投递结果经 {@link EmailSendLogRecorder} 落 im_email_send_log。
 *
 * <p>{@link NotificationTarget#address()} 为收件邮箱；{@link RenderedMessage#subject()} 为主题、
 * {@code body} 为正文，{@code contentType=HTML} 时按 HTML 发送。同步 SMTP 投递（编排层异步调用），
 * 无重试——SMTP 已受理即视为发出，退信等异步事件不在本链路。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class EmailChannelSender implements NotificationChannelSender {

    private final EmailRuntimeConfig runtimeConfig;
    private final EmailSendLogRecorder logRecorder;

    @Override
    public NotificationChannel channel() {
        return NotificationChannel.EMAIL;
    }

    @Override
    public boolean enabled() {
        return runtimeConfig.resolve().ready();
    }

    @Override
    public ChannelDeliveryResult send(NotificationTarget target, RenderedMessage message) {
        String to = target.address();
        if (!StringUtils.hasText(to)) {
            return ChannelDeliveryResult.skipped("empty email");
        }
        EmailRuntimeConfig.Settings settings = runtimeConfig.resolve();
        String taskId = UUID.randomUUID().toString();
        String scene = message.context().get(NotificationContext.SCENE);
        try {
            JavaMailSender sender = buildSender(settings);
            MimeMessage mime = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mime, true, "UTF-8");
            helper.setFrom(settings.from());
            helper.setTo(to);
            helper.setSubject(message.subject() == null ? "" : message.subject());
            helper.setText(message.body() == null ? "" : message.body(), message.isHtml());
            sender.send(mime);
            log.info("event=notify.email.sent action=send taskId={} to={}", taskId, EmailSendLogRecorder.maskEmail(to));
            logRecorder.record(taskId, to, message.templateCode(), scene, message.subject(), true, null);
            return ChannelDeliveryResult.success(taskId);
        } catch (Exception e) {
            log.warn("event=notify.email.fail action=send taskId={} to={} err={}",
                    taskId, EmailSendLogRecorder.maskEmail(to), e.toString());
            logRecorder.record(taskId, to, message.templateCode(), scene, message.subject(), false, e.getMessage());
            return ChannelDeliveryResult.failed(e.getMessage());
        }
    }

    /**
     * 按生效配置构造 {@link JavaMailSender}。抽成 protected 便于测试注入桩件。
     */
    protected JavaMailSender buildSender(EmailRuntimeConfig.Settings settings) {
        JavaMailSenderImpl sender = new JavaMailSenderImpl();
        sender.setHost(settings.host());
        if (settings.port() != null) {
            sender.setPort(settings.port());
        }
        sender.setUsername(settings.username());
        sender.setPassword(settings.password());
        sender.setDefaultEncoding("UTF-8");
        Properties props = new Properties();
        props.put("mail.smtp.auth", String.valueOf(StringUtils.hasText(settings.username())));
        props.put("mail.smtp.starttls.enable", String.valueOf(!settings.ssl()));
        props.put("mail.smtp.ssl.enable", String.valueOf(settings.ssl()));
        sender.setJavaMailProperties(props);
        return sender;
    }
}
