package com.xy.lucky.rpc.api.database.outbox;

import com.xy.lucky.domain.po.ImOutboxPo;

import java.util.List;

/**
 * mq 消息表 Dubbo服务接口，用于保证消息是否发送成功
 */
public interface ImOutboxDubboService {

    /**
     * 获取消息列表
     *
     * @return 消息列表
     */
    List<ImOutboxPo> queryList();


    /**
     * 获取单个消息
     *
     * @param id 消息ID
     * @return 消息信息
     */
    ImOutboxPo queryOne(Long id);

    /**
     * 按 id + shard_key 精确查询（分片后命中单一分片，避免全分片 scatter）。
     *
     * @param id       outbox 主键
     * @param shardKey 分片键（会话消息=session_id，否则=message_id）
     */
    ImOutboxPo queryOneByShard(Long id, Long shardKey);

    /**
     * 按 id + shard_key 精确更新（分片路由到单一分片）。
     *
     * @param fields   仅承载待更新字段的 PO（不含 id，避免写入 SET）
     * @param id       outbox 主键
     * @param shardKey 分片键
     */
    Boolean modifyByShard(ImOutboxPo fields, Long id, Long shardKey);

    /**
     * 原子领取一条待补投记录（防多实例重复领取）：仅当记录仍为指定状态且 next_try_time 仍陈旧时，
     * 把 next_try_time 续租到 leaseUntil；命中(更新 1 行)返回 true，未命中(已被他人领取/状态已变)返回 false。
     *
     * @param id                outbox 主键
     * @param shardKey          分片键
     * @param status            期望状态(通常 PENDING)
     * @param dueBeforeEpochMs   仅领取 next_try_time <= 此刻(或为 null)的陈旧记录
     * @param leaseUntilEpochMs  领取成功后把 next_try_time 推进到此刻
     * @return 是否由本次调用成功领取
     */
    boolean claimForRecovery(Long id, Long shardKey, Short status, Long dueBeforeEpochMs, Long leaseUntilEpochMs);

    /**
     * 保存消息
     *
     * @param outboxPo 消息信息
     * @return 是否成功
     */
    Boolean create(ImOutboxPo outboxPo);

    /**
     * 批量保存消息
     *
     * @param list 待保存的消息列表
     * @return 是否成功
     */
    Boolean createBatch(List<ImOutboxPo> list);

    /**
     * 更新消息
     *
     * @param outboxPo 待更新的消息信息
     * @return 是否成功
     */
    Boolean modify(ImOutboxPo outboxPo);

    /**
     * 保存或更新消息
     *
     * @param outboxPo 消息信息
     * @return 是否成功
     */
    boolean createOrModify(ImOutboxPo outboxPo);

    /**
     * 删除消息
     *
     * @param id id
     * @return 是否成功
     */
    Boolean removeOne(Long id);

    /**
     * 批量获取待发送的消息
     *
     * @param status 状态
     * @param limit  限制数量
     * @return 消息列表
     */
    List<ImOutboxPo> queryByStatus(Short status, Integer limit);

    /**
     * 补投扫描：按状态取“到期/陈旧”的记录，命中 (outbox_status, next_try_time) 复合索引并按 next_try_time 升序。
     * 用于大表下高效、公平地捞取需要补投的 outbox（只取 next_try_time <= dueBefore 或为 null 的记录）。
     *
     * @param status          状态（通常 PENDING）
     * @param dueBeforeEpochMs 到期阈值（epoch 毫秒，UTC）；仅取 next_try_time 早于此值的记录
     * @param limit           限制数量
     * @return 待补投记录列表
     */
    List<ImOutboxPo> queryRecoverable(Short status, Long dueBeforeEpochMs, Integer limit);

    /**
     * 根据业务消息 ID 和状态查询 Outbox 记录。
     *
     * @param messageId 业务消息 ID
     * @param status    状态
     * @param limit     限制数量
     * @return 消息列表
     */
    List<ImOutboxPo> queryByMessageIdAndStatus(Long messageId, Short status, Integer limit);

    /**
     * 更新消息状态
     *
     * @param id       消息ID
     * @param status   状态
     * @param attempts 尝试次数
     * @return 是否更新成功
     */
    Boolean modifyStatus(Long id, Short status, Integer attempts);

    /**
     * 更新消息为发送失败
     *
     * @param id        消息ID
     * @param lastError 错误信息
     * @param attempts  尝试次数
     * @return 是否更新成功
     */
    Boolean modifyToFailed(Long id, String lastError, Integer attempts);
}
