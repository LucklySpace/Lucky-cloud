package com.xy.lucky.business.notification;

import com.xy.lucky.business.repository.group.GroupDomainRepository;
import com.xy.lucky.domain.po.ImGroupMemberPo;
import com.xy.lucky.rpc.api.message.NotificationCategory;
import com.xy.lucky.rpc.api.message.NotificationDubboService;
import com.xy.lucky.rpc.api.message.NotificationRequest;
import com.xy.lucky.utils.time.DateTimeUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * 通知中心——业务侧通知的<b>通用编排入口</b>。
 *
 * <p>职责边界（对标主流 IM）：
 * <ul>
 *   <li>本类只负责「发什么、发给谁」：事件类型({@link NotificationEventType})、收件人解析、属性/requestId 组装；
 *       提供与领域无关的通用能力 {@link #notify}/{@link #notifyAll}/{@link #notifySystem}，
 *       以及群等领域便捷方法。</li>
 *   <li>「投递能力」内聚在<b>消息模块</b>，经 {@link NotificationDubboService} RPC 调用——一次调用、逐人下发。</li>
 * </ul>
 * 对客户端的事件结构保持不变。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationCenter {

    @DubboReference
    private NotificationDubboService notificationDubboService;

    private final GroupDomainRepository groupDomainRepository;

    // ==================== 通用能力 ====================

    /** 业务通知：单收件人（不持久化，客户端重连会刷新列表）。 */
    public void notify(String recipientId, NotificationEvent event) {
        if (!StringUtils.hasText(recipientId) || event == null) {
            return;
        }
        dispatch(NotificationCategory.BUSINESS, List.of(recipientId), event, false);
    }

    /** 业务通知：多收件人（去重、忽略空值；一次 RPC 逐人下发）。 */
    public void notifyAll(Collection<String> recipientIds, NotificationEvent event) {
        List<String> recipients = distinct(recipientIds);
        if (recipients.isEmpty() || event == null) {
            return;
        }
        dispatch(NotificationCategory.BUSINESS, recipients, event, false);
    }

    /**
     * 系统通知：向若干用户下发系统级消息（公告/维护/登录提醒等），走 {@code SYSTEM_NOTIFICATION(900)}。
     * 默认<b>持久化</b>——离线用户重连后补投，避免系统级消息丢失。
     */
    public void notifySystem(Collection<String> recipientIds, String eventType,
                             String title, String content, Map<String, Object> attributes) {
        List<String> recipients = distinct(recipientIds);
        if (recipients.isEmpty() || !StringUtils.hasText(eventType)) {
            return;
        }
        emit(NotificationRequest.of(NotificationCategory.SYSTEM, eventType)
                .recipients(recipients)
                .requestId(UUID.randomUUID().toString())
                .entity("system", null)
                .title(title)
                .content(content)
                .persist(true)
                .attributes(attributes)
                .build());
    }

    // ==================== 群领域便捷方法 ====================

    /** 群通知扇出：解析群成员后一次下发（共享同一 requestId，代表同一逻辑事件）。 */
    public void notifyGroupMembers(Long groupId,
                                   NotificationEventType type,
                                   Long actorId,
                                   Long targetUserId,
                                   Map<String, Object> extraAttributes) {
        if (groupId == null || type == null) {
            return;
        }
        List<String> recipients = Optional.ofNullable(groupDomainRepository.listGroupMembers(groupId))
                .orElseGet(Collections::emptyList).stream()
                .filter(Objects::nonNull)
                .map(ImGroupMemberPo::getUserId)
                .filter(Objects::nonNull)
                .map(String::valueOf)
                .distinct()
                .toList();
        if (recipients.isEmpty()) {
            return;
        }
        NotificationEvent event = NotificationEvent.of(type)
                .requestId(type.type() + ":" + groupId + ":" + DateTimeUtils.getCurrentUTCTimestamp())
                .entity("group", groupId)
                .actor(actorId)
                .target(targetUserId)
                .attribute("groupId", groupId)
                .attribute("operatorId", actorId)
                .attribute("targetUserId", targetUserId)
                .attributes(extraAttributes)
                .build();
        notifyAll(recipients, event);
    }

    /** 通知被移出者本人（其已不在群，无法通过群扇出触达）。 */
    public void notifyGroupMemberRemoved(Long groupId, Long operatorId, Long targetUserId) {
        if (groupId == null || targetUserId == null) {
            return;
        }
        notify(String.valueOf(targetUserId), NotificationEvent.of(NotificationEventType.GROUP_MEMBER_REMOVED)
                .requestId(groupId + ":" + targetUserId)
                .entity("group_member", groupId + ":" + targetUserId)
                .actor(operatorId)
                .target(targetUserId)
                .attribute("groupId", groupId)
                .build());
    }

    // ==================== 底座 ====================

    private void dispatch(NotificationCategory category, List<String> recipients, NotificationEvent event, boolean persist) {
        emit(NotificationRequest.of(category, event.type().type())
                .recipients(recipients)
                .requestId(event.requestId())
                .entity(event.entityType(), event.entityId())
                .actor(event.actorId())
                .target(event.targetId())
                .persist(persist)
                .attributes(event.attributes())
                .build());
    }

    private void emit(NotificationRequest request) {
        try {
            notificationDubboService.notify(request);
        } catch (Exception e) {
            log.warn("通知下发调用失败: category={}, eventType={}, recipients={}, reason={}",
                    request.category(), request.eventType(), request.recipientIds().size(), e.getMessage());
        }
    }

    private static List<String> distinct(Collection<String> recipientIds) {
        if (CollectionUtils.isEmpty(recipientIds)) {
            return List.of();
        }
        return recipientIds.stream().filter(StringUtils::hasText).distinct().toList();
    }
}
