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
     * 删除会话信息
     *
     * @param chatId 会话视图ID
     */
    Boolean removeOne(Long chatId);
}
