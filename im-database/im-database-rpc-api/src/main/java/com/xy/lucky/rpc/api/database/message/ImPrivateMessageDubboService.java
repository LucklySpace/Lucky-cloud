package com.xy.lucky.rpc.api.database.message;

import com.xy.lucky.domain.po.ImPrivateMessagePo;

import java.util.List;

public interface ImPrivateMessageDubboService {

    /**
     * 查询会话消息列表
     *
     * @param sessionId    会话ID
     * @param minSequence  最小消息序列（用于增量拉取）
     * @param limit        限制条数
     * @return 消息列表
     */
    List<ImPrivateMessagePo> queryList(Long sessionId, Long minSequence, Integer limit);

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
    ImPrivateMessagePo queryOne(Long messageId);

    /**
     * 插入消息
     *
     * @param messagePo 消息
     * @return 插入结果
     */
    Boolean create(ImPrivateMessagePo messagePo);

    /**
     * 批量插入消息
     *
     * @param messagePoList 消息列表
     * @return 批量插入结果
     */
    Boolean createBatch(List<ImPrivateMessagePo> messagePoList);

    /**
     * 更新消息
     *
     * @param messagePo 消息
     * @return 更新结果
     */
    Boolean modify(ImPrivateMessagePo messagePo);

    /**
     * 删除消息
     *
     * @param messageId 消息ID
     * @return 删除结果
     */
    Boolean removeOne(Long messageId);
}
