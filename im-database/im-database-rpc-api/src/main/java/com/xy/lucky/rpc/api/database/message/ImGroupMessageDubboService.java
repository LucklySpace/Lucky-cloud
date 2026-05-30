package com.xy.lucky.rpc.api.database.message;

import com.xy.lucky.domain.po.ImMessagePo;

import java.util.List;

public interface ImGroupMessageDubboService {

    /**
     * 查询会话消息列表
     *
     * @param sessionId   会话ID
     * @param minSequence 最小消息序列（用于增量拉取）
     * @param limit       限制条数
     * @return 消息列表
     */
    List<ImMessagePo> queryList(Long sessionId, Long minSequence, Integer limit);

    /**
     * 查询会话当前最大消息序列。
     *
     * @param sessionId 会话ID
     * @return 最大消息序列，不存在时返回 0
     */
    Long queryMaxSequenceBySession(Long sessionId);

    /**
     * 查询消息
     *
     * @param messageId 消息ID
     * @return 消息
     */
    ImMessagePo queryOne(Long messageId);

    /**
     * 插入消息
     *
     * @param messagePo 消息
     * @return 是否成功
     */
    boolean create(ImMessagePo messagePo);

    /**
     * 批量插入消息
     *
     * @param messagePoList 消息列表
     * @return 是否成功
     */
    boolean createBatch(List<ImMessagePo> messagePoList);

    /**
     * 更新消息
     *
     * @param messagePo 消息
     * @return 是否成功
     */
    boolean modify(ImMessagePo messagePo);

    /**
     * 删除消息
     *
     * @param messageId 群组消息ID
     * @return 是否成功
     */
    boolean removeOne(Long messageId);
}
