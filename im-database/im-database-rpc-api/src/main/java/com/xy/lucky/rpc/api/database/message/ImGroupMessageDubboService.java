package com.xy.lucky.rpc.api.database.message;

import com.xy.lucky.domain.po.ImGroupMessagePo;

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
    List<ImGroupMessagePo> queryList(Long sessionId, Long minSequence, Integer limit);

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
    ImGroupMessagePo queryOne(Long messageId);

    /**
     * 按发送人和客户端请求 ID 查询群消息，用于发送重试幂等。
     *
     * @param fromId        发送人 ID
     * @param messageTempId 客户端请求 ID（历史字段名）
     * @return 已持久化消息，不存在返回 null
     */
    ImGroupMessagePo queryOneBySenderRequest(Long fromId, String messageTempId);

    /**
     * 插入消息
     *
     * @param messagePo 消息
     * @return 是否成功
     */
    Boolean create(ImGroupMessagePo messagePo);

    /**
     * 按 from_id + message_temp_id 幂等插入群消息。
     *
     * @param messagePo 消息
     * @return true=新插入；false=同一发送请求已存在
     */
    Boolean createIgnoreDuplicateRequest(ImGroupMessagePo messagePo);

    Boolean createBatch(List<ImGroupMessagePo> messagePoList);

    Boolean modify(ImGroupMessagePo messagePo);

    Boolean removeOne(Long messageId);
}
