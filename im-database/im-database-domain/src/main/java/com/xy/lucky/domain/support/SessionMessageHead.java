package com.xy.lucky.domain.support;

import com.xy.lucky.domain.po.ImGroupMessagePo;
import com.xy.lucky.domain.po.ImPrivateMessagePo;

import java.time.LocalDateTime;

/**
 * 会话消息摘要（内存视图），供聊天列表、已读游标与撤回/编辑等跨表逻辑复用。
 * 不绑定具体物理表（私聊 / 群聊 / 系统消息各自独立存储）。
 */
public record SessionMessageHead(
        Long messageId,
        Long sessionId,
        Long fromId,
        Integer messageContentType,
        Object message,
        LocalDateTime messageTime,
        Long sequence,
        String messageTempId,
        Long replyToMessageId,
        Object extra) {

    public static SessionMessageHead fromPrivate(ImPrivateMessagePo po) {
        if (po == null) {
            return null;
        }
        return new SessionMessageHead(
                po.getMessageId(),
                po.getSessionId(),
                po.getFromId(),
                po.getMessageContentType(),
                po.getMessage(),
                po.getMessageTime(),
                po.getSequence(),
                po.getMessageTempId(),
                po.getReplyToMessageId(),
                po.getExtra());
    }

    public static SessionMessageHead fromGroup(ImGroupMessagePo po) {
        if (po == null) {
            return null;
        }
        return new SessionMessageHead(
                po.getMessageId(),
                po.getSessionId(),
                po.getFromId(),
                po.getMessageContentType(),
                po.getMessage(),
                po.getMessageTime(),
                po.getSequence(),
                po.getMessageTempId(),
                po.getReplyToMessageId(),
                po.getExtra());
    }
}
