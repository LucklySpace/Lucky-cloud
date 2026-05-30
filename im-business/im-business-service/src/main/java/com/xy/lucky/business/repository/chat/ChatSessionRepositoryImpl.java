package com.xy.lucky.business.repository.chat;

import com.xy.lucky.domain.po.ImChatPo;
import com.xy.lucky.domain.po.ImGroupPo;
import com.xy.lucky.domain.po.ImMessagePo;
import com.xy.lucky.domain.po.ImSessionPo;
import com.xy.lucky.domain.po.ImSessionReadCursorPo;
import com.xy.lucky.domain.po.ImUserDataPo;
import com.xy.lucky.rpc.api.database.chat.ImChatDubboService;
import com.xy.lucky.rpc.api.database.group.ImGroupDubboService;
import com.xy.lucky.rpc.api.database.message.ImGroupMessageDubboService;
import com.xy.lucky.rpc.api.database.message.ImSingleMessageDubboService;
import com.xy.lucky.rpc.api.database.session.ImSessionDubboService;
import com.xy.lucky.rpc.api.database.session.ImSessionReadCursorDubboService;
import com.xy.lucky.rpc.api.database.user.ImUserDataDubboService;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * {@link ChatSessionRepository} 默认实现：委托多个 Dubbo 数据库服务。
 */
@Repository
public class ChatSessionRepositoryImpl implements ChatSessionRepository {

    @DubboReference
    private ImChatDubboService chatDubboService;
    @DubboReference
    private ImSessionDubboService sessionDubboService;
    @DubboReference
    private ImSessionReadCursorDubboService sessionReadCursorDubboService;
    @DubboReference
    private ImUserDataDubboService userDataDubboService;
    @DubboReference
    private ImGroupDubboService groupDubboService;
    @DubboReference
    private ImSingleMessageDubboService singleMessageDubboService;
    @DubboReference
    private ImGroupMessageDubboService groupMessageDubboService;

    @Override
    public List<ImChatPo> listChatsByUserAndSequence(Long userId, Long sequence) {
        return chatDubboService.queryList(userId, sequence);
    }

    @Override
    public ImChatPo findChat(Long userId, Long sessionId) {
        return chatDubboService.queryOne(userId, sessionId);
    }

    @Override
    public boolean createChat(ImChatPo chatPo) {
        return Boolean.TRUE.equals(chatDubboService.create(chatPo));
    }

    @Override
    public boolean modifyChat(ImChatPo chatPo) {
        return chatDubboService.modify(chatPo);
    }

    @Override
    public List<ImSessionPo> listSessionsByIds(List<Long> sessionIds) {
        return sessionDubboService.queryListByIds(sessionIds);
    }

    @Override
    public ImSessionPo findSession(Long sessionId) {
        return sessionDubboService.queryOne(sessionId);
    }

    @Override
    public ImSessionPo findSessionBySingleUsers(Long userA, Long userB) {
        return sessionDubboService.queryOneBySingleUsers(userA, userB);
    }

    @Override
    public ImSessionPo findSessionByGroupId(Long groupId) {
        return sessionDubboService.queryOneByGroupId(groupId);
    }

    @Override
    public boolean createSession(ImSessionPo sessionPo) {
        return Boolean.TRUE.equals(sessionDubboService.create(sessionPo));
    }

    @Override
    public void createOrModifyReadCursor(ImSessionReadCursorPo cursorPo) {
        sessionReadCursorDubboService.createOrModify(cursorPo);
    }

    @Override
    public ImUserDataPo findUserData(Long userId) {
        return userDataDubboService.queryOne(userId);
    }

    @Override
    public List<ImUserDataPo> listUserDataByIds(List<Long> userIds) {
        return userDataDubboService.queryListByIds(userIds);
    }

    @Override
    public ImGroupPo findGroup(Long groupId) {
        return groupDubboService.queryOne(groupId);
    }

    @Override
    public List<ImGroupPo> listGroupsByIds(List<Long> groupIds) {
        return groupDubboService.queryListByIds(groupIds);
    }

    @Override
    public List<ImMessagePo> listSingleMessages(Long sessionId, Long fromSequenceExclusive, int limit) {
        return singleMessageDubboService.queryList(sessionId, fromSequenceExclusive, limit);
    }

    @Override
    public List<ImMessagePo> listGroupMessages(Long sessionId, Long fromSequenceExclusive, int limit) {
        return groupMessageDubboService.queryList(sessionId, fromSequenceExclusive, limit);
    }
}
