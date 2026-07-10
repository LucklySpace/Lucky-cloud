package com.xy.lucky.message.rpc;

import com.xy.lucky.message.service.MessageService;
import com.xy.lucky.rpc.api.message.BusinessNotificationEvent;
import com.xy.lucky.rpc.api.message.NotificationDubboService;
import com.xy.lucky.rpc.api.message.NotificationRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboService;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 通知投递能力实现——通知「发送」这件事内聚在消息模块。
 *
 * <p>路由数据驱动：信令码取自 {@code request.category().code()}（业务=903/系统=900/管控=901/广播=1004）。
 * 逐个收件人生成独立事件（eventId/时间/收件人逐人生成，targetId 缺省回落收件人本人），
 * 经 {@link MessageService#deliverNotification} 投递：在线直推，离线且 {@code persist} 为真时落库补投。
 * 展示/控制项（title/content/priority/silent/badge）并入 {@code attributes} 随事件下发，
 * 保持 {@link BusinessNotificationEvent} 结构不变（im-connect 转发、客户端解析皆兼容）。
 */
@Slf4j
@DubboService
@RequiredArgsConstructor
public class NotificationDubboServiceImpl implements NotificationDubboService {

    private final MessageService messageService;

    @Override
    public void notify(NotificationRequest request) {
        if (request == null
                || request.category() == null
                || CollectionUtils.isEmpty(request.recipientIds())
                || !StringUtils.hasText(request.eventType())) {
            return;
        }
        int code = request.category().code();
        Map<String, Object> attributes = enrichAttributes(request);

        int delivered = 0;
        for (String recipientId : request.recipientIds()) {
            if (!StringUtils.hasText(recipientId)) {
                continue;
            }
            BusinessNotificationEvent event = new BusinessNotificationEvent(
                    UUID.randomUUID().toString(),
                    1,
                    request.eventType(),
                    request.requestId(),
                    request.entityType(),
                    request.entityId(),
                    request.actorId(),
                    recipientId,
                    request.targetId() != null ? request.targetId() : recipientId,
                    System.currentTimeMillis(),
                    attributes
            );
            try {
                messageService.deliverNotification(code, event, recipientId, request.persist());
                delivered++;
            } catch (Exception e) {
                log.warn("通知下发失败: eventType={}, recipientId={}, reason={}",
                        request.eventType(), recipientId, e.getMessage());
            }
        }
        log.info("通知已下发: category={}, eventType={}, requestId={}, persist={}, delivered={}/{}",
                request.category(), request.eventType(), request.requestId(), request.persist(),
                delivered, request.recipientIds().size());
    }

    /** 展示/控制项并入 attributes（仅非默认值），保持事件顶层结构不变。 */
    private Map<String, Object> enrichAttributes(NotificationRequest request) {
        Map<String, Object> attributes = new HashMap<>(
                request.attributes() == null ? Map.of() : request.attributes());
        if (StringUtils.hasText(request.title())) {
            attributes.put("title", request.title());
        }
        if (StringUtils.hasText(request.content())) {
            attributes.put("content", request.content());
        }
        if (request.priority() != 0) {
            attributes.put("priority", request.priority());
        }
        if (request.silent()) {
            attributes.put("silent", true);
        }
        if (request.badge() != null) {
            attributes.put("badge", request.badge());
        }
        return attributes;
    }
}
