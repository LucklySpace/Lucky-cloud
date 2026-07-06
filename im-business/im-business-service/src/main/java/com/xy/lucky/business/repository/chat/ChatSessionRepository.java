package com.xy.lucky.business.repository.chat;

import com.xy.lucky.domain.po.*;

import java.util.List;

/**
 * 会话与聊天列表相关的持久化网关。
 *
 * <p>聚合 {@code im_chat}、{@code im_session}、已读游标及消息尾部查询等能力，
 * 支撑 IM 客户端「会话列表 / 未读数 / 最后一条消息摘要」等读模型。
 */
public interface ChatSessionRepository {

    List<ImChatPo> listChatsByUserAndSequence(Long userId, Long sequence);

    ImChatPo findChat(Long userId, Long sessionId);

    boolean createChat(ImChatPo chatPo);

    boolean modifyChat(ImChatPo chatPo);

    List<ImSessionPo> listSessionsByIds(List<Long> sessionIds);

    ImSessionPo findSession(Long sessionId);

    ImSessionPo findSessionBySingleUsers(Long userA, Long userB);

    ImSessionPo findSessionByGroupId(Long groupId);

    boolean createSession(ImSessionPo sessionPo);

    void createOrModifyReadCursor(ImSessionReadCursorPo cursorPo);

    ImUserDataPo findUserData(Long userId);

    List<ImUserDataPo> listUserDataByIds(List<Long> userIds);

    ImGroupPo findGroup(Long groupId);

    List<ImGroupPo> listGroupsByIds(List<Long> groupIds);

    List<ImPrivateMessagePo> listPrivateMessages(Long sessionId, Long fromSequenceExclusive, int limit);

    List<ImGroupMessagePo> listGroupMessages(Long sessionId, Long fromSequenceExclusive, int limit);
}
