package com.xy.lucky.push.notify.channel.push;

import com.xy.lucky.push.config.PushProperties;
import com.xy.lucky.push.notify.ChannelDeliveryResult;
import com.xy.lucky.push.notify.NotificationChannelSender;
import com.xy.lucky.push.notify.NotificationTarget;
import com.xy.lucky.push.notify.RenderedMessage;
import com.xy.lucky.push.service.PushTaskService;
import com.xy.lucky.rpc.api.push.dto.PushSendResult;
import com.xy.lucky.rpc.api.push.enums.NotificationChannel;
import com.xy.lucky.rpc.api.push.enums.PushCategory;
import com.xy.lucky.rpc.api.push.enums.PushResultStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * PUSH 渠道：把通知包装成离线推送任务，完全复用现有 task/attempt/provider 链路（不另起投递）。
 *
 * <p>{@link NotificationTarget#address()} 即接收者 userId；im-push 内部再按设备与 {@code PushChannel} 扇出到
 * APNs/FCM/国内厂商。渠道开关沿用 {@code lucky.im.push.enabled}，与设备推送同一总闸。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PushChannelSender implements NotificationChannelSender {

    private final PushTaskService pushTaskService;
    private final PushProperties pushProperties;

    @Override
    public NotificationChannel channel() {
        return NotificationChannel.PUSH;
    }

    @Override
    public boolean enabled() {
        return pushProperties.isEnabled();
    }

    @Override
    public ChannelDeliveryResult send(NotificationTarget target, RenderedMessage message) {
        String receiverId = target.address();
        PushCategory category = parseCategory(message.category());
        try {
            PushSendResult result = pushTaskService.enqueueDirect(
                    receiverId, message.subject(), message.body(), category);
            if (result != null && result.getStatus() == PushResultStatus.SENT) {
                return ChannelDeliveryResult.success(result.getTaskId());
            }
            String detail = result == null ? "no result" : result.getDetail();
            return ChannelDeliveryResult.skipped(detail);
        } catch (Exception e) {
            log.warn("event=notify.push.fail action=enqueue receiverId={} err={}", receiverId, e.toString());
            return ChannelDeliveryResult.failed(e.getMessage());
        }
    }

    private PushCategory parseCategory(String category) {
        if (category == null || category.isBlank()) {
            return PushCategory.MESSAGE;
        }
        try {
            return PushCategory.valueOf(category.trim().toUpperCase());
        } catch (IllegalArgumentException ignored) {
            return PushCategory.MESSAGE;
        }
    }
}
