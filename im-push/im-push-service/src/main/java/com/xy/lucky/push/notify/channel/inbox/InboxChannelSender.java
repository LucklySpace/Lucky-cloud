package com.xy.lucky.push.notify.channel.inbox;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.xy.lucky.domain.po.ImSystemNoticePo;
import com.xy.lucky.domain.po.ImSystemNoticeUserPo;
import com.xy.lucky.push.notify.ChannelDeliveryResult;
import com.xy.lucky.push.notify.NotificationChannelSender;
import com.xy.lucky.push.notify.NotificationTarget;
import com.xy.lucky.push.notify.RenderedMessage;
import com.xy.lucky.rpc.api.push.enums.NotificationChannel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;

/**
 * INBOX 渠道：站内信落库。为每个收件人写一条 {@code im_system_notice} + 一条 {@code im_system_notice_user}
 * 关联（未读），通过 Dubbo 调 im-database 的通知服务。
 *
 * <p>{@link NotificationTarget#address()} 为 userId。{@code notice_id} 用 {@link IdWorker#getId()} 本地雪花显式赋值——
 * im-database 侧全局 {@code id-type: auto}、而该 PO 的主键无显式 ASSIGN_ID，不赋值会被排除出 INSERT 触发非空约束。
 * im-database 不可达或落库失败时降级为 {@link ChannelDeliveryResult#failed}（不抛，不影响其它渠道/收件人）。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class InboxChannelSender implements NotificationChannelSender {

    /** 通知类型：统一通知中心下发。im_system_notice.notice_type 非空。 */
    private static final short NOTICE_TYPE_NOTIFICATION = 0;
    private static final short STATUS_ONLINE = 1;
    private static final short READ_UNREAD = 0;

    private final NotifyRpcClients rpcClients;

    @Override
    public NotificationChannel channel() {
        return NotificationChannel.INBOX;
    }

    @Override
    public boolean enabled() {
        // 站内信无独立开关：只要 im-database 在线就可用；不可达时按失败降级。
        return true;
    }

    @Override
    public ChannelDeliveryResult send(NotificationTarget target, RenderedMessage message) {
        String userId = target.address();
        if (!StringUtils.hasText(userId)) {
            return ChannelDeliveryResult.skipped("empty userId");
        }
        Long uid;
        try {
            uid = Long.valueOf(userId.trim());
        } catch (NumberFormatException e) {
            return ChannelDeliveryResult.skipped("non-numeric userId");
        }
        try {
            long noticeId = IdWorker.getId();
            ImSystemNoticePo notice = new ImSystemNoticePo();
            notice.setNoticeId(noticeId);
            notice.setNoticeType(NOTICE_TYPE_NOTIFICATION);
            notice.setTitle(message.subject());
            notice.setContent(message.body() == null ? "" : message.body());
            notice.setPriority((short) 0);
            notice.setNoticeStatus(STATUS_ONLINE);
            notice.setPublishTime(LocalDateTime.now());

            if (!Boolean.TRUE.equals(rpcClients.getSystemNoticeService().create(notice))) {
                return ChannelDeliveryResult.failed("notice not persisted");
            }

            ImSystemNoticeUserPo noticeUser = new ImSystemNoticeUserPo();
            noticeUser.setNoticeId(noticeId);
            noticeUser.setUserId(uid);
            noticeUser.setReadStatus(READ_UNREAD);
            if (!Boolean.TRUE.equals(rpcClients.getSystemNoticeUserService().create(noticeUser))) {
                return ChannelDeliveryResult.failed("notice-user not persisted");
            }
            return ChannelDeliveryResult.success(String.valueOf(noticeId));
        } catch (Exception e) {
            log.warn("event=notify.inbox.fail action=persist userId={} err={}", userId, e.toString());
            return ChannelDeliveryResult.failed(e.getMessage());
        }
    }
}
