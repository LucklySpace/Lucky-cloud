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
     * 按消息主键批量查询（会话列表取每个会话最后一条消息用，消灭逐会话查询的 N+1）。
     *
     * @param messageIds 消息 ID 列表（雪花，全局唯一）
     * @return 命中的消息；入参为空或全部不存在时返回空列表，不保证与入参同序
     */
    List<ImPrivateMessagePo> queryListByIds(List<Long> messageIds);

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
     * 按发送人和客户端请求 ID 查询消息，用于发送重试幂等。
     *
     * @param fromId        发送人 ID
     * @param messageTempId 客户端请求 ID（历史字段名）
     * @return 已持久化消息，不存在返回 null
     */
    ImPrivateMessagePo queryOneBySenderRequest(Long fromId, String messageTempId);

    /**
     * 插入消息
     *
     * @param messagePo 消息
     * @return 插入结果
     */
    Boolean create(ImPrivateMessagePo messagePo);

    /**
     * 按 message_id 幂等插入消息。
     *
     * @param messagePo 消息
     * @return true=新插入；false=message_id 已存在。其他唯一约束冲突应继续抛出，避免吞掉序号冲突。
     */
    Boolean createIgnoreDuplicateMessageId(ImPrivateMessagePo messagePo);

    /**
     * 按 from_id + message_temp_id 幂等插入消息。
     *
     * @param messagePo 消息
     * @return true=新插入；false=同一发送请求已存在
     */
    Boolean createIgnoreDuplicateRequest(ImPrivateMessagePo messagePo);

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
