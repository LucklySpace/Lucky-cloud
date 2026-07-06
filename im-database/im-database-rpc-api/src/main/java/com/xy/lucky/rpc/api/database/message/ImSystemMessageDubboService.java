package com.xy.lucky.rpc.api.database.message;

import com.xy.lucky.domain.po.ImSystemMessagePo;

import java.util.List;

public interface ImSystemMessageDubboService {

    /**
     * 查询用户系统消息列表
     *
     * @param toUserId    目标用户ID
     * @param minSequence 最小消息序列（用于增量拉取）
     * @param limit       限制条数
     * @return 消息列表
     */
    List<ImSystemMessagePo> queryListByToUser(Long toUserId, Long minSequence, Integer limit);

    /**
     * 查询用户当前最大消息序列。
     *
     * @param toUserId 目标用户ID
     * @return 最大消息序列，不存在时返回 0
     */
    Long queryMaxSequenceByToUser(Long toUserId);

    /**
     * 查询消息
     *
     * @param messageId 消息ID
     * @return 消息
     */
    ImSystemMessagePo queryOne(Long messageId);

    /**
     * 插入消息
     *
     * @param messagePo 消息
     * @return 插入结果
     */
    Boolean create(ImSystemMessagePo messagePo);

    /**
     * 批量插入消息
     *
     * @param messagePoList 消息列表
     * @return 批量插入结果
     */
    Boolean createBatch(List<ImSystemMessagePo> messagePoList);

    /**
     * 更新消息
     *
     * @param messagePo 消息
     * @return 更新结果
     */
    Boolean modify(ImSystemMessagePo messagePo);

    /**
     * 删除消息
     *
     * @param messageId 消息ID
     * @return 删除结果
     */
    Boolean removeOne(Long messageId);
}
