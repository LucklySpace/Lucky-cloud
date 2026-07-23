package com.xy.lucky.message.repository;

import com.xy.lucky.domain.po.*;
import com.xy.lucky.rpc.api.database.chat.ImChatDubboService;
import com.xy.lucky.rpc.api.database.group.ImGroupExtDubboService;
import com.xy.lucky.rpc.api.database.group.ImGroupMemberDubboService;
import com.xy.lucky.rpc.api.database.message.ImGroupMessageDubboService;
import com.xy.lucky.rpc.api.database.message.ImPrivateMessageDubboService;
import com.xy.lucky.rpc.api.database.session.ImSessionDubboService;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.stereotype.Repository;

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

    @Override
    public boolean createPrivateMessage(ImPrivateMessagePo po) {
        return Boolean.TRUE.equals(privateMessageDubboService.create(po));
    }

    @Override
    public boolean createPrivateMessageIgnoreDuplicateMessageId(ImPrivateMessagePo po) {
        return Boolean.TRUE.equals(privateMessageDubboService.createIgnoreDuplicateMessageId(po));
    }

    @Override
    public boolean createGroupMessage(ImGroupMessagePo po) {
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
        return privateMessageDubboService.queryOneBySenderRequest(fromId, messageTempId);
    }

    @Override
    public ImGroupMessagePo findGroupMessageBySenderRequest(Long fromId, String messageTempId) {
        return groupMessageDubboService.queryOneBySenderRequest(fromId, messageTempId);
    }

    @Override
    public boolean createPrivateMessageIgnoreDuplicateRequest(ImPrivateMessagePo po) {
        return Boolean.TRUE.equals(privateMessageDubboService.createIgnoreDuplicateRequest(po));
    }

    @Override
    public boolean createGroupMessageIgnoreDuplicateRequest(ImGroupMessagePo po) {
        return Boolean.TRUE.equals(groupMessageDubboService.createIgnoreDuplicateRequest(po));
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
