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

    /**
     * 批量取 userId 对这些好友的备注行（会话标题要按「好友备注 > 昵称」显示）。
     * 删好友是逻辑删除，已被自动过滤，返回的即有效关系。
     */
    List<ImFriendshipPo> listFriendships(Long userId, List<Long> friendIds);

    /**
     * 批量取 userId <b>本人</b>在这些群的成员行（会话标题要按「我的群备注 > 群名」显示）。
     * 群备注私有、每人一份，故只能按本人取，且逐个请求者不同。
     */
    List<ImGroupMemberPo> listMyMemberships(Long userId, List<Long> groupIds);

    List<ImPrivateMessagePo> listPrivateMessages(Long sessionId, Long fromSequenceExclusive, int limit);

    List<ImGroupMessagePo> listGroupMessages(Long sessionId, Long fromSequenceExclusive, int limit);

    /** 按消息主键批量取（会话列表最后一条消息用，消灭逐会话 N+1）。 */
    List<ImPrivateMessagePo> listPrivateMessagesByIds(List<Long> messageIds);

    List<ImGroupMessagePo> listGroupMessagesByIds(List<Long> messageIds);
}
