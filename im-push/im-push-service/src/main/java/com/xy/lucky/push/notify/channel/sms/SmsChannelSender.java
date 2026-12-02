package com.xy.lucky.push.notify.channel.sms;

import com.xy.lucky.push.notify.ChannelDeliveryResult;
import com.xy.lucky.push.notify.NotificationChannelSender;
import com.xy.lucky.push.notify.NotificationTarget;
import com.xy.lucky.push.notify.RenderedMessage;
import com.xy.lucky.push.notify.channel.sms.PhoneNumbers.Normalized;
import com.xy.lucky.rpc.api.push.dto.NotificationContext;
import com.xy.lucky.rpc.api.push.enums.NotificationChannel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.Duration;

/**
 * SMS 渠道：<b>受理</b>语义——校验号码、任务入 {@link SmsOutbox}、落 ACCEPTED 审计即返回；
 * 真正外呼（泳道路由 / 故障转移 / 重试 / 死信）由 {@link SmsDeliveryWorker} 后台完成，服务商 RT 抖动不进调用方入口。
 *
 * <p>{@link #acceptInline()} 为 true：编排层同步调用本方法并把结果如实反映到 RPC 返回值，
 * 调用方（如 im-auth 登录发码）拿到 accepted 即表示任务已持久化。入队失败如实返回 failed，绝不伪装成已受理。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SmsChannelSender implements NotificationChannelSender {

    private final SmsChannelProperties properties;
    private final SmsRouter router;
    private final SmsOutbox outbox;
    private final SmsSendLogRecorder logRecorder;

    @Override
    public NotificationChannel channel() {
        return NotificationChannel.SMS;
    }

    @Override
    public boolean enabled() {
        return properties.isEnabled() && router.anyProviderConfigured();
    }

    @Override
    public boolean acceptInline() {
        return true;
    }

    @Override
    public ChannelDeliveryResult send(NotificationTarget target, RenderedMessage message) {
        Normalized normalized = router.normalize(target.address());
        if (normalized == null) {
            return ChannelDeliveryResult.skipped("empty phone");
        }
        if (!StringUtils.hasText(message.body()) && message.variables().isEmpty()) {
            return ChannelDeliveryResult.skipped("empty content");
        }
        Duration maxAge = message.expireSeconds() != null && message.expireSeconds() > 0
                ? Duration.ofSeconds(message.expireSeconds())
                : properties.getOutbox().getDefaultMaxAge();
        String phone = target.address().trim();
        String taskId = SmsOutbox.newTaskId();
        // 先落 ACCEPTED 再入队：worker 是异步的,入队后可能立刻投出并回写 SENT,若受理行还没插入则回写落空
        logRecorder.accept(taskId, phone, normalized,
                firstNonBlank(message.context().get(NotificationContext.SCENE), message.templateCode()),
                message.context().get(NotificationContext.DEVICE_ID),
                message.context().get(NotificationContext.CLIENT_IP));
        try {
            outbox.enqueue(taskId, new SmsOutbox.Payload(phone, message.templateCode(), message.body(),
                    message.variables()), maxAge);
        } catch (Exception e) {
            log.warn("event=notify.sms.accept status=failed taskId={} phone={} err={}",
                    taskId, SmsSendLogRecorder.maskPhone(phone), e.toString());
            logRecorder.terminal(taskId, SmsSendStatus.DEAD, 0, "enqueue-failed", e.getMessage());
            return ChannelDeliveryResult.failed("outbox enqueue failed: " + e.getMessage());
        }
        log.info("event=notify.sms.accept status=queued taskId={} phone={} template={} lane={}",
                taskId, SmsSendLogRecorder.maskPhone(phone), message.templateCode(),
                normalized.domestic() ? "domestic" : "international");
        return ChannelDeliveryResult.success(taskId);
    }

    private static String firstNonBlank(String a, String b) {
        return StringUtils.hasText(a) ? a : b;
    }
}
