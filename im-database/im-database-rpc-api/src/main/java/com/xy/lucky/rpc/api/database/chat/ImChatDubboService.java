package com.xy.lucky.rpc.api.database.chat;

import com.xy.lucky.domain.po.ImChatPo;

import java.util.List;

/**
 * 聊天Dubbo服务接口
 */
public interface ImChatDubboService {

    /**
     * 查询某个会话的用户视图记录
     *
     * @param userId    用户ID
     * @param sessionId 会话ID
     */
    ImChatPo queryOne(Long userId, Long sessionId);

    /**
     * 批量查询用户在某会话下的聊天视图行。
     */
    List<ImChatPo> queryByUserAndSessionIds(Long userId, List<Long> sessionIds);

    /**
     * 同一会话下批量查询多个用户的聊天视图。
     */
    List<ImChatPo> queryBySessionIdAndUserIds(Long sessionId, List<Long> userIds);

    /**
     * 批量创建或更新聊天视图。
     */
    Boolean createOrModifyBatch(List<ImChatPo> chatList);

    /**
     * 查询用户所有会话
     *
     * @param userId          用户ID
     * @param minLastSequence 最小 last_sequence（用于增量拉取）
     */
    List<ImChatPo> queryList(Long userId, Long minLastSequence);

    /**
     * 插入会话信息
     *
     * @param chatPo 会话信息
     */
    Boolean create(ImChatPo chatPo);

    /**
     * 更新会话信息
     *
     * @param chatPo 会话信息
     */
    Boolean modify(ImChatPo chatPo);

    /**
     * 创建或更新会话信息
     *
     * @param chatPo 会话信息
     */
    Boolean createOrModify(ImChatPo chatPo);

    /**
     * 收到新消息时，对<b>已存在</b>的会话视图做原子更新：接收方未读 {@code +1}（真实计数，
     * 与序号是否连续无关），发送方视图未读清零并推进读游标；会话头（last_message_id/last_chat_time/
     * sequence）随最新序号前移（sequence 取 GREATEST 防乱序回退）。
     *
     * @param head       会话头（owner/session/lastMessageId/sequence/lastChatTime）
     * @param senderView 是否发送方自己的视图
     * @return 是否命中已存在会话行；{@code false} 表示会话尚不存在，需调用 {@link #createChatView(ImChatPo)} 新建
     */
    Boolean incrementChatViewIfExists(ImChatPo head, boolean senderView);

    /**
     * 视图合并刷写：一次把未读数增加 {@code delta}（接收方视图），或已读推进（发送方视图，delta 忽略）。
     * 供上游把同一 (owner, session) 短窗口内的 N 次 +1 合并为一次 RPC；不存在返回 false 由调用方走创建。
     */
    Boolean incrementChatViewBy(ImChatPo head, boolean senderView, int delta);

    /**
     * 新建会话视图（head 需已含 chatId/unreadCount/readSeq）。
     *
     * @return 成功返回 {@code true}；命中「用户-会话」唯一键（并发下他人已建）返回 {@code false}，
     *         由调用方回退到 {@link #incrementChatViewIfExists(ImChatPo, boolean)} 自增。
     */
    Boolean createChatView(ImChatPo head);

    /**
     * 删除会话信息
     *
     * @param chatId 会话视图ID
     */
    Boolean removeOne(Long chatId);
}
