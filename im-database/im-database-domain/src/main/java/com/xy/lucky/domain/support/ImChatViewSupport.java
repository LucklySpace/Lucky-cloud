package com.xy.lucky.domain.support;

import com.xy.lucky.domain.po.ImChatPo;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * 用户聊天视图（im_chat）更新时的公共计算逻辑。
 */
public final class ImChatViewSupport {

    public static final short CHAT_SWITCH_OFF = 0;

    private ImChatViewSupport() {
    }

    public static long computeUnread(long sequence, long readSeq) {
        return Math.max(0L, sequence - readSeq);
    }

    public static ImChatPo buildUpdatedView(
            ImChatPo existing,
            Long sessionId,
            Long ownerId,
            SessionMessageHead messageHead,
            boolean senderView,
            Supplier<Long> newChatIdSupplier) {
        if (sessionId == null || ownerId == null || messageHead == null) {
            return null;
        }
        long currentReadSeq = existing == null ? 0L : Optional.ofNullable(existing.getReadSeq()).orElse(0L);
        long sequence = Optional.ofNullable(messageHead.sequence()).orElse(0L);
        long readSeq = senderView ? sequence : currentReadSeq;
        long unread = computeUnread(sequence, readSeq);
        LocalDateTime lastChatTime = Optional.ofNullable(messageHead.messageTime())
                .orElse(LocalDateTime.now(ZoneOffset.UTC));

        return new ImChatPo()
                .setChatId(existing == null ? newChatIdSupplier.get() : existing.getChatId())
                .setOwnerId(ownerId)
                .setSessionId(sessionId)
                .setIsMute(existing == null ? CHAT_SWITCH_OFF : existing.getIsMute())
                .setIsTop(existing == null ? CHAT_SWITCH_OFF : existing.getIsTop())
                .setLastMessageId(messageHead.messageId())
                .setSequence(sequence)
                .setReadSeq(readSeq)
                .setUnreadCount(unread)
                .setLastChatTime(lastChatTime);
    }
}
