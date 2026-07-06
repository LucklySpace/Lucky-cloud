package com.xy.lucky.message.repository;

import com.xy.lucky.domain.po.*;

import java.util.List;

/**
 * 消息域数据访问网关：会话、聊天视图、私聊/群聊消息表与群成员查询。
 */
public interface MessageDataRepository {

    boolean createPrivateMessage(ImPrivateMessagePo po);

    boolean createGroupMessage(ImGroupMessagePo po);

    List<ImPrivateMessagePo> listPrivateMessages(Long sessionId, Long fromSequenceExclusive, int limit);

    List<ImGroupMessagePo> listGroupMessages(Long sessionId, Long fromSequenceExclusive, int limit);

    ImPrivateMessagePo findPrivateMessage(Long messageId);

    ImGroupMessagePo findGroupMessage(Long messageId);

    boolean modifyPrivateMessage(ImPrivateMessagePo po);

    boolean modifyGroupMessage(ImGroupMessagePo po);

    Long maxSequenceForPrivateSession(Long sessionId);

    Long maxSequenceForGroupSession(Long sessionId);

    ImSessionPo findSessionBySingleUsers(Long fromUserId, Long toUserId);

    boolean createSession(ImSessionPo session);

    ImSessionPo findSessionByGroupId(Long groupId);

    List<ImGroupMemberPo> listGroupMembers(Long groupId);

    ImChatPo findChat(Long userId, Long sessionId);

    boolean createOrModifyChat(ImChatPo chatPo);

    ImSessionPo findSession(Long sessionId);

    ImGroupMemberPo findGroupMember(Long groupId, Long userId);
}
