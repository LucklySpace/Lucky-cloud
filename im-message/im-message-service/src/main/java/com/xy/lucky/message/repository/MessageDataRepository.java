package com.xy.lucky.message.repository;

import com.xy.lucky.domain.po.ImChatPo;
import com.xy.lucky.domain.po.ImGroupMemberPo;
import com.xy.lucky.domain.po.ImMessagePo;
import com.xy.lucky.domain.po.ImSessionPo;

import java.util.List;

/**
 * 消息域数据访问网关：会话、聊天视图、单/群消息表与群成员查询。
 *
 * <p>将 {@link com.xy.lucky.message.service.impl.MessageServiceImpl} 中的 Dubbo 调用收口，
 * 便于消息落库、序列号生成与下行分发链路的独立演进与测试。
 */
public interface MessageDataRepository {

    boolean createSingleMessage(ImMessagePo po);

    boolean createGroupMessage(ImMessagePo po);

    List<ImMessagePo> listSingleMessages(Long sessionId, Long fromSequenceExclusive, int limit);

    List<ImMessagePo> listGroupMessages(Long sessionId, Long fromSequenceExclusive, int limit);

    ImSessionPo findSessionBySingleUsers(Long fromUserId, Long toUserId);

    boolean createSession(ImSessionPo session);

    ImSessionPo findSessionByGroupId(Long groupId);

    List<ImGroupMemberPo> listGroupMembers(Long groupId);

    ImChatPo findChat(Long userId, Long sessionId);

    boolean createOrModifyChat(ImChatPo chatPo);

    Long maxSequenceForGroupSession(Long sessionId);

    Long maxSequenceForSingleSession(Long sessionId);

    ImMessagePo findGroupMessage(Long messageId);

    ImMessagePo findSingleMessage(Long messageId);

    ImSessionPo findSession(Long sessionId);

    ImGroupMemberPo findGroupMember(Long groupId, Long userId);

    boolean modifyGroupMessage(ImMessagePo po);

    boolean modifySingleMessage(ImMessagePo po);
}
