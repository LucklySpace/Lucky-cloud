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

    /**
     * 构建「收到新消息」时的会话头（owner/session/lastMessageId/sequence/lastChatTime），<b>不含未读</b>。
     * 未读改由 DB 侧原子自增维护（真实计数），与序号是否连续无关，故不再用 {@code sequence - readSeq} 减法
     * （序号本地化 block-size>1 会产生空洞，减法会虚高未读）。
     */
    public static ImChatPo buildInboundHead(Long sessionId, Long ownerId, SessionMessageHead messageHead) {
        if (sessionId == null || ownerId == null || messageHead == null) {
            return null;
        }
        long sequence = Optional.ofNullable(messageHead.sequence()).orElse(0L);
        LocalDateTime lastChatTime = Optional.ofNullable(messageHead.messageTime())
                .orElse(LocalDateTime.now(ZoneOffset.UTC));
        return new ImChatPo()
                .setOwnerId(ownerId)
                .setSessionId(sessionId)
                .setLastMessageId(messageHead.messageId())
                .setSequence(sequence)
                .setLastChatTime(lastChatTime);
    }

    /**
     * 会话视图<b>首次</b>创建时补齐初值：分配 chatId、静音/置顶默认关、
     * 发送方视图未读=0 且读游标=sequence，接收方视图未读=1 且读游标=0。
     */
    public static void initNewView(ImChatPo head, boolean senderView, Supplier<Long> newChatIdSupplier) {
        long sequence = Optional.ofNullable(head.getSequence()).orElse(0L);
        head.setChatId(newChatIdSupplier.get())
                .setIsMute(CHAT_SWITCH_OFF)
                .setIsTop(CHAT_SWITCH_OFF)
                .setReadSeq(senderView ? sequence : 0L)
                .setUnreadCount(senderView ? 0L : 1L);
    }
}
