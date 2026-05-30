package com.xy.lucky.message.repository;

import com.xy.lucky.domain.po.ImChatPo;
import com.xy.lucky.domain.po.ImGroupMemberPo;
import com.xy.lucky.domain.po.ImMessagePo;
import com.xy.lucky.domain.po.ImSessionPo;
import com.xy.lucky.rpc.api.database.chat.ImChatDubboService;
import com.xy.lucky.rpc.api.database.group.ImGroupMemberDubboService;
import com.xy.lucky.rpc.api.database.message.ImGroupMessageDubboService;
import com.xy.lucky.rpc.api.database.message.ImSingleMessageDubboService;
import com.xy.lucky.rpc.api.database.session.ImSessionDubboService;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * {@link MessageDataRepository} 默认实现。
 */
@Repository
public class MessageDataRepositoryImpl implements MessageDataRepository {

    @DubboReference
    private ImSessionDubboService sessionDubboService;
    @DubboReference
    private ImSingleMessageDubboService singleMessageDubboService;
    @DubboReference
    private ImGroupMessageDubboService groupMessageDubboService;
    @DubboReference
    private ImGroupMemberDubboService groupMemberDubboService;
    @DubboReference
    private ImChatDubboService chatDubboService;

    @Override
    public boolean createSingleMessage(ImMessagePo po) {
        return Boolean.TRUE.equals(singleMessageDubboService.create(po));
    }

    @Override
    public boolean createGroupMessage(ImMessagePo po) {
        return Boolean.TRUE.equals(groupMessageDubboService.create(po));
    }

    @Override
    public List<ImMessagePo> listSingleMessages(Long sessionId, Long fromSequenceExclusive, int limit) {
        return singleMessageDubboService.queryList(sessionId, fromSequenceExclusive, limit);
    }

    @Override
    public List<ImMessagePo> listGroupMessages(Long sessionId, Long fromSequenceExclusive, int limit) {
        return groupMessageDubboService.queryList(sessionId, fromSequenceExclusive, limit);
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
    public Long maxSequenceForGroupSession(Long sessionId) {
        return groupMessageDubboService.queryMaxSequenceBySession(sessionId);
    }

    @Override
    public Long maxSequenceForSingleSession(Long sessionId) {
        return singleMessageDubboService.queryMaxSequenceBySession(sessionId);
    }

    @Override
    public ImMessagePo findGroupMessage(Long messageId) {
        return groupMessageDubboService.queryOne(messageId);
    }

    @Override
    public ImMessagePo findSingleMessage(Long messageId) {
        return singleMessageDubboService.queryOne(messageId);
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
    public boolean modifyGroupMessage(ImMessagePo po) {
        return Boolean.TRUE.equals(groupMessageDubboService.modify(po));
    }

    @Override
    public boolean modifySingleMessage(ImMessagePo po) {
        return Boolean.TRUE.equals(singleMessageDubboService.modify(po));
    }
}
