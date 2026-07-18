package com.xy.lucky.message.message.outbox;

import com.xy.lucky.domain.po.ImOutboxPo;

import java.util.List;

/**
 * Outbox 记录服务，负责消息投递状态在数据库中的流转。
 */
public interface OutboxRecordService {

    /**
     * 创建待发送的 Outbox 记录。
     *
     * @param messageId  业务消息 ID
     * @param payload    投递负载
     * @param exchange   目标交换机
     * @param routingKey 路由键
     * @return Outbox 主键 ID
     */
    Long createPending(String messageId, String sessionId, String payload, String exchange, String routingKey);

    /**
     * 标记 Outbox 已发送到 Broker。
     *
     * @param outboxId  Outbox 主键 ID
     * @param attempts  已尝试次数
     */
    void markSent(Long outboxId, Long shardKey, int attempts);

    /**
     * 标记 Outbox 进入待重试状态。
     *
     * @param outboxId   Outbox 主键 ID
     * @param shardKey   分片键（用于分片路由，避免全分片 scatter）
     * @param attempts   已尝试次数
     * @param nextTryAt  下次重试时间戳
     * @param reason     失败原因
     */
    void markPendingForRetry(Long outboxId, Long shardKey, int attempts, long nextTryAt, String reason);

    /**
     * 标记 Outbox 进入死信状态。
     *
     * @param outboxId  Outbox 主键 ID
     * @param shardKey  分片键（用于分片路由）
     * @param attempts  已尝试次数
     * @param reason    死信原因
     */
    void markDlx(Long outboxId, Long shardKey, int attempts, String reason);

    /**
     * 客户端 ACK 后，把该业务消息仍处 SENT 的 outbox 记录推进到 DELIVERED（送达确认，A 档）。
     * <p>1:1 精确；群聊为粗粒度——任一成员 ACK 即标记该 messageId 的 SENT 记录为 DELIVERED，
     * 不追求逐成员精确（逐成员需回执表）。幂等：无 SENT 记录时空操作，重复 ACK 不改终态。
     *
     * @param messageId 业务消息 ID
     * @return 是否有记录被推进到 DELIVERED
     */
    boolean markDeliveredByMessageId(String messageId);

    /**
     * 原子领取一条待补投记录（DB 侧条件更新）：仅当记录仍为 PENDING 且 next_try_time 仍陈旧(<=dueBefore)时，
     * 把 next_try_time 续租到 {@code leaseUntil}，命中返回 true，否则 false。
     *
     * <p>治「补投重复投递」：SELECT 候选后由本方法原子领取——并发多实例只有一个能领到同一条记录（第一条
     * UPDATE 命中后其余的 next_try_time 条件不再成立），跨实例彻底幂等；未领到的实例跳过、不重复发布。
     *
     * @param outboxId         Outbox 主键 ID
     * @param shardKey         分片键（单分片精确路由）
     * @param dueBeforeEpochMs 仅领取 next_try_time <= 此刻(或为空)的陈旧记录（epoch 毫秒）
     * @param leaseUntilEpochMs 领取成功后续租到的时间戳（epoch 毫秒）
     * @return 是否由本次调用成功领取
     */
    boolean claimForRecovery(Long outboxId, Long shardKey, long dueBeforeEpochMs, long leaseUntilEpochMs);

    /**
     * 补投扫描：取 nextTryTime 早于 dueBeforeEpochMs（或为 null）的待投递记录，命中复合索引、按时间升序。
     *
     * @param dueBeforeEpochMs 到期阈值（epoch 毫秒，UTC）
     * @param limit            限制数量
     */
    List<ImOutboxPo> recoverPending(long dueBeforeEpochMs, int limit);
}
