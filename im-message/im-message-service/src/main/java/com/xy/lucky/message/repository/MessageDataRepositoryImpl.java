package com.xy.lucky.message.repository;

import com.xy.lucky.domain.po.*;
import com.xy.lucky.message.config.MessageArchiveProperties;
import com.xy.lucky.rpc.api.database.chat.ImChatDubboService;
import com.xy.lucky.rpc.api.database.group.ImGroupExtDubboService;
import com.xy.lucky.rpc.api.database.group.ImGroupMemberDubboService;
import com.xy.lucky.rpc.api.database.message.ImGroupMessageDubboService;
import com.xy.lucky.rpc.api.database.message.ImPrivateMessageDubboService;
import com.xy.lucky.rpc.api.database.session.ImSessionDubboService;
import jakarta.annotation.Resource;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

@Repository
public class MessageDataRepositoryImpl implements MessageDataRepository {

    @DubboReference
    private ImSessionDubboService sessionDubboService;
    @DubboReference
    private ImPrivateMessageDubboService privateMessageDubboService;
    @DubboReference
    private ImGroupMessageDubboService groupMessageDubboService;
    @DubboReference
    private ImGroupMemberDubboService groupMemberDubboService;
    @DubboReference
    private ImChatDubboService chatDubboService;
    @DubboReference
    private ImGroupExtDubboService groupExtDubboService;

    /** 存档开关：关档时正文不落库，发送幂等改走 {@link #sendDedupStore}。默认开=现状零变化。 */
    @Resource
    private MessageArchiveProperties archiveProperties;
    @Resource
    private SendDedupStore sendDedupStore;

    @Override
    public boolean createPrivateMessage(ImPrivateMessagePo po) {
        if (!archiveProperties.isEnabled()) {
            return true; // 关档：不写正文，视为成功让编排继续
        }
        return Boolean.TRUE.equals(privateMessageDubboService.create(po));
    }

    @Override
    public boolean createPrivateMessageIgnoreDuplicateMessageId(ImPrivateMessagePo po) {
        if (!archiveProperties.isEnabled()) {
            return true; // 关档：不写正文（按 messageId 去重交客户端 upsert 兜底）
        }
        return Boolean.TRUE.equals(privateMessageDubboService.createIgnoreDuplicateMessageId(po));
    }

    @Override
    public boolean createGroupMessage(ImGroupMessagePo po) {
        if (!archiveProperties.isEnabled()) {
            return true; // 关档：不写正文，视为成功让编排继续
        }
        return Boolean.TRUE.equals(groupMessageDubboService.create(po));
    }

    @Override
    public List<ImPrivateMessagePo> listPrivateMessages(Long sessionId, Long fromSequenceExclusive, int limit) {
        return privateMessageDubboService.queryList(sessionId, fromSequenceExclusive, limit);
    }

    @Override
    public List<ImGroupMessagePo> listGroupMessages(Long sessionId, Long fromSequenceExclusive, int limit) {
        List<ImGroupMessagePo> list = groupMessageDubboService.queryList(sessionId, fromSequenceExclusive, limit);
        return list == null ? List.of() : list;
    }

    @Override
    public ImPrivateMessagePo findPrivateMessage(Long messageId) {
        return privateMessageDubboService.queryOne(messageId);
    }

    @Override
    public ImGroupMessagePo findGroupMessage(Long messageId) {
        return groupMessageDubboService.queryOne(messageId);
    }

    @Override
    public ImPrivateMessagePo findPrivateMessageBySenderRequest(Long fromId, String messageTempId) {
        if (!archiveProperties.isEnabled()) {
            SendDedupStore.Snapshot s = sendDedupStore.find(fromId, messageTempId);
            return s == null ? null : toPrivatePo(s);
        }
        return privateMessageDubboService.queryOneBySenderRequest(fromId, messageTempId);
    }

    @Override
    public ImGroupMessagePo findGroupMessageBySenderRequest(Long fromId, String messageTempId) {
        if (!archiveProperties.isEnabled()) {
            SendDedupStore.Snapshot s = sendDedupStore.find(fromId, messageTempId);
            return s == null ? null : toGroupPo(s);
        }
        return groupMessageDubboService.queryOneBySenderRequest(fromId, messageTempId);
    }

    @Override
    public boolean createPrivateMessageIgnoreDuplicateRequest(ImPrivateMessagePo po) {
        if (!archiveProperties.isEnabled()) {
            return sendDedupStore.reserve(po.getFromId(), po.getMessageTempId(), snapshotOf(po));
        }
        return Boolean.TRUE.equals(privateMessageDubboService.createIgnoreDuplicateRequest(po));
    }

    @Override
    public boolean createGroupMessageIgnoreDuplicateRequest(ImGroupMessagePo po) {
        if (!archiveProperties.isEnabled()) {
            return sendDedupStore.reserve(po.getFromId(), po.getMessageTempId(), snapshotOf(po));
        }
        return Boolean.TRUE.equals(groupMessageDubboService.createIgnoreDuplicateRequest(po));
    }

    // ---- 关档模式辅助：PO ⇄ 幂等快照（只含 fillXxxFromExisting 回填所需字段）----

    private SendDedupStore.Snapshot snapshotOf(ImPrivateMessagePo po) {
        return new SendDedupStore.Snapshot(po.getMessageId(), po.getSequence(), epochMilli(po.getMessageTime()), po.getSessionId());
    }

    private SendDedupStore.Snapshot snapshotOf(ImGroupMessagePo po) {
        return new SendDedupStore.Snapshot(po.getMessageId(), po.getSequence(), epochMilli(po.getMessageTime()), po.getSessionId());
    }

    private ImPrivateMessagePo toPrivatePo(SendDedupStore.Snapshot s) {
        ImPrivateMessagePo po = new ImPrivateMessagePo();
        po.setMessageId(s.messageId());
        po.setSequence(s.sequence());
        po.setSessionId(s.sessionId());
        po.setMessageTime(localDateTime(s.messageTimeEpochMs()));
        return po;
    }

    private ImGroupMessagePo toGroupPo(SendDedupStore.Snapshot s) {
        ImGroupMessagePo po = new ImGroupMessagePo();
        po.setMessageId(s.messageId());
        po.setSequence(s.sequence());
        po.setSessionId(s.sessionId());
        po.setMessageTime(localDateTime(s.messageTimeEpochMs()));
        return po;
    }

    private static Long epochMilli(LocalDateTime time) {
        return time == null ? null : time.toInstant(ZoneOffset.UTC).toEpochMilli();
    }

    private static LocalDateTime localDateTime(Long epochMs) {
        return epochMs == null ? null : LocalDateTime.ofInstant(Instant.ofEpochMilli(epochMs), ZoneOffset.UTC);
    }

    @Override
    public boolean modifyPrivateMessage(ImPrivateMessagePo po) {
        return Boolean.TRUE.equals(privateMessageDubboService.modify(po));
    }

    @Override
    public boolean modifyGroupMessage(ImGroupMessagePo po) {
        return Boolean.TRUE.equals(groupMessageDubboService.modify(po));
    }

    @Override
    public Long maxSequenceForPrivateSession(Long sessionId) {
        return privateMessageDubboService.queryMaxSequenceBySession(sessionId);
    }

    @Override
    public Long maxSequenceForGroupSession(Long sessionId) {
        return groupMessageDubboService.queryMaxSequenceBySession(sessionId);
    }

    @Override
    public ImSessionPo findSessionBySingleUsers(Long fromUserId, Long toUserId) {
        return sessionDubboService.queryOneBySingleUsers(fromUserId, toUserId);
    }

    @Override
    public boolean createSession(ImSessionPo session) {
        return Boolean.TRUE.equals(sessionDubboService.create(session));
    }

    @Override
    public ImSessionPo findSessionByGroupId(Long groupId) {
        return sessionDubboService.queryOneByGroupId(groupId);
    }

    @Override
    public List<ImGroupMemberPo> listGroupMembers(Long groupId) {
        return groupMemberDubboService.queryList(groupId);
    }

    @Override
    public ImChatPo findChat(Long userId, Long sessionId) {
        return chatDubboService.queryOne(userId, sessionId);
    }

    @Override
    public boolean createOrModifyChat(ImChatPo chatPo) {
        return Boolean.TRUE.equals(chatDubboService.createOrModify(chatPo));
    }

    @Override
    public boolean incrementChatViewIfExists(ImChatPo head, boolean senderView) {
        return Boolean.TRUE.equals(chatDubboService.incrementChatViewIfExists(head, senderView));
    }

    @Override
    public boolean incrementChatViewBy(ImChatPo head, boolean senderView, int delta) {
        return Boolean.TRUE.equals(chatDubboService.incrementChatViewBy(head, senderView, delta));
    }

    @Override
    public boolean createChatView(ImChatPo head) {
        return Boolean.TRUE.equals(chatDubboService.createChatView(head));
    }

    @Override
    public ImSessionPo findSession(Long sessionId) {
        return sessionDubboService.queryOne(sessionId);
    }

    @Override
    public ImGroupMemberPo findGroupMember(Long groupId, Long userId) {
        return groupMemberDubboService.queryOne(groupId, userId);
    }

    @Override
    public ImGroupExtPo findGroupExt(Long groupId) {
        return groupExtDubboService.queryOne(groupId);
    }
}
