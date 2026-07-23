package com.xy.lucky.message.repository;

import com.xy.lucky.domain.po.*;

import java.util.List;

/**
 * 消息域数据访问网关：会话、聊天视图、私聊/群聊消息表与群成员查询。
 */
public interface MessageDataRepository {

    boolean createPrivateMessage(ImPrivateMessagePo po);

    boolean createPrivateMessageIgnoreDuplicateMessageId(ImPrivateMessagePo po);

    boolean createGroupMessage(ImGroupMessagePo po);

    List<ImPrivateMessagePo> listPrivateMessages(Long sessionId, Long fromSequenceExclusive, int limit);

    List<ImGroupMessagePo> listGroupMessages(Long sessionId, Long fromSequenceExclusive, int limit);

    ImPrivateMessagePo findPrivateMessage(Long messageId);

    ImGroupMessagePo findGroupMessage(Long messageId);

    ImPrivateMessagePo findPrivateMessageBySenderRequest(Long fromId, String messageTempId);

    ImGroupMessagePo findGroupMessageBySenderRequest(Long fromId, String messageTempId);

    boolean createPrivateMessageIgnoreDuplicateRequest(ImPrivateMessagePo po);

    boolean createGroupMessageIgnoreDuplicateRequest(ImGroupMessagePo po);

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

    /** 收到新消息：对已存在会话视图原子更新未读（接收方 +1、发送方清零）；返回是否命中已存在会话。 */
    boolean incrementChatViewIfExists(ImChatPo head, boolean senderView);

    /** 合并版视图刷写：接收方未读一次 +delta；不存在返回 false 由调用方创建。 */
    boolean incrementChatViewBy(ImChatPo head, boolean senderView, int delta);

    /** 新建会话视图；唯一键冲突返回 false 交调用方回退自增。 */
    boolean createChatView(ImChatPo head);

    ImSessionPo findSession(Long sessionId);

    ImGroupMemberPo findGroupMember(Long groupId, Long userId);

    /**
     * 查询群扩展配置（用于撤回时间窗口校验等）。
     *
     * @param groupId 群 ID
     * @return 群扩展配置，不存在时返回 null
     */
    ImGroupExtPo findGroupExt(Long groupId);
}
