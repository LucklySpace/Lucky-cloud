package com.xy.lucky.business.repository.chat;

import com.xy.lucky.domain.po.ImChatPo;
import com.xy.lucky.domain.po.ImGroupPo;
import com.xy.lucky.domain.po.ImMessagePo;
import com.xy.lucky.domain.po.ImSessionPo;
import com.xy.lucky.domain.po.ImSessionReadCursorPo;
import com.xy.lucky.domain.po.ImUserDataPo;

import java.util.List;

/**
 * 会话与聊天列表相关的持久化网关。
 *
 * <p>聚合 {@code im_chat}、{@code im_session}、已读游标及消息尾部查询等能力，
 * 支撑 IM 客户端「会话列表 / 未读数 / 最后一条消息摘要」等读模型。
 */
public interface ChatSessionRepository {

    /** 按用户与游标查询会话列表（增量同步）。 */
    List<ImChatPo> listChatsByUserAndSequence(Long userId, Long sequence);

    /** 按用户与会话 ID 查询单条会话行。 */
    ImChatPo findChat(Long userId, Long sessionId);

    /** 创建会话行（用户维度 chat 视图）。 */
    boolean createChat(ImChatPo chatPo);

    /** 更新会话行（未读、已读游标等）。 */
    boolean modifyChat(ImChatPo chatPo);

    /** 批量加载会话元数据。 */
    List<ImSessionPo> listSessionsByIds(List<Long> sessionIds);

    /** 按会话 ID 查询会话。 */
    ImSessionPo findSession(Long sessionId);

    /** 单聊双方查询已有会话。 */
    ImSessionPo findSessionBySingleUsers(Long userA, Long userB);

    /** 按群 ID 查询群会话。 */
    ImSessionPo findSessionByGroupId(Long groupId);

    /** 创建会话元数据。 */
    boolean createSession(ImSessionPo sessionPo);

    /** 创建或更新已读游标（IM 已读回执与多端同步）。 */
    void createOrModifyReadCursor(ImSessionReadCursorPo cursorPo);

    /** 查询用户资料（用于单聊会话展示名/头像）。 */
    ImUserDataPo findUserData(Long userId);

    /** 批量查询用户资料。 */
    List<ImUserDataPo> listUserDataByIds(List<Long> userIds);

    /** 查询群资料（用于群会话展示）。 */
    ImGroupPo findGroup(Long groupId);

    /** 批量查询群资料。 */
    List<ImGroupPo> listGroupsByIds(List<Long> groupIds);

    /** 单聊消息表：按会话与起始序列拉取列表（含 lastMessage 摘要场景）。 */
    List<ImMessagePo> listSingleMessages(Long sessionId, Long fromSequenceExclusive, int limit);

    /** 群聊消息表：按会话与起始序列拉取列表。 */
    List<ImMessagePo> listGroupMessages(Long sessionId, Long fromSequenceExclusive, int limit);
}
