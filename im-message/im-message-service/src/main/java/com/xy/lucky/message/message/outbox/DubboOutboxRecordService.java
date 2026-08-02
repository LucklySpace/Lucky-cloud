package com.xy.lucky.message.message.outbox;

import com.xy.lucky.domain.po.ImOutboxPo;
import com.xy.lucky.message.config.MessageRpcClients;
import com.xy.lucky.rpc.api.database.outbox.ImOutboxDubboService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

/**
 * 基于 Dubbo 数据服务的 Outbox 记录实现。
 * 这里只负责数据库状态持久化，不承载额外业务语义。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DubboOutboxRecordService implements OutboxRecordService {

    @DubboReference
    private ImOutboxDubboService outboxDubboService;

    private final OutboxStateMachine stateMachine;
    private final MessageRpcClients messageRpcClients;
    private final OutboxBatchInserter batchInserter;

    /**
     * 创建待发送 Outbox 记录。
     *
     * @param messageId  业务消息 ID
     * @param payload    投递负载
     * @param exchange   交换机
     * @param routingKey 路由键
     * @return Outbox 主键 ID
     */
    @Override
    public Long createPending(String messageId, String sessionId, String payload, String exchange, String routingKey) {
        Long businessMessageId = parseRequiredLong(messageId, "messageId");
        // 分片键：会话消息用 sessionId（与消息表 session_id 同片共置）；
        // 控制类(视频信令)/离线补投无 sessionId 时用 messageId 兜底均匀分布
        Long shardSessionId = StringUtils.hasText(sessionId) ? parseOptionalLong(sessionId) : null;
        if (shardSessionId == null) {
            shardSessionId = businessMessageId;
        }
        Long outboxId = messageRpcClients.getBizIdService().nextOutboxId();
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        ImOutboxPo po = new ImOutboxPo()
                .setId(outboxId)
                .setMessageId(businessMessageId)
                .setShardKey(shardSessionId)
                .setPayload(payload)
                .setExchange(exchange)
                .setRoutingKey(routingKey)
                .setAttempts(0)
                .setOutboxStatus(stateMachine.transit(null, OutboxEvent.CREATE).value())
                .setNextTryTime(now);
        // group commit：阻塞到本条所在批次落库才返回，持久化后再发布的不变量不变
        if (!batchInserter.submit(po)) {
            throw new IllegalStateException("创建 Outbox 记录失败");
        }
        return outboxId;
    }

    /**
     * 标记记录已成功发送到 Broker。
     *
     * @param outboxId Outbox 主键 ID
     * @param attempts 当前尝试次数
     */
    @Override
    public void markSent(Long outboxId, Long shardKey, int attempts) {
        updateById(outboxId, shardKey, current -> stateMachine.transit(current, OutboxEvent.BROKER_ACK), attempts, null, null);
    }

    /**
     * 标记记录待重试。
     *
     * @param outboxId  Outbox 主键 ID
     * @param attempts  当前尝试次数
     * @param nextTryAt 下次重试时间戳
     * @param reason    失败原因
     */
    @Override
    public void markPendingForRetry(Long outboxId, Long shardKey, int attempts, long nextTryAt, String reason) {
        updateById(outboxId, shardKey, current -> stateMachine.transit(current, OutboxEvent.BROKER_NACK), attempts, nextTryAt, reason);
    }

    /**
     * 标记记录进入死信状态。
     *
     * @param outboxId Outbox 主键 ID
     * @param attempts 当前尝试次数
     * @param reason   死信原因
     */
    @Override
    public void markDlx(Long outboxId, Long shardKey, int attempts, String reason) {
        updateById(outboxId, shardKey, current -> stateMachine.transit(current, OutboxEvent.RETRY_EXHAUSTED), attempts, null, reason);
    }

    /**
     * 送达确认（A 档）：把该业务消息仍处 SENT 的 outbox 记录推进到 DELIVERED。
     * 群聊可能有多条 broker 记录，逐条推进；1:1 通常 1~2 条。幂等：无 SENT 记录即空操作。
     */
    @Override
    public boolean markDeliveredByMessageId(String messageId) {
        Long businessMessageId = parseOptionalLong(messageId);
        if (businessMessageId == null) {
            return false;
        }
        List<ImOutboxPo> records = outboxDubboService.queryByMessageIdAndStatus(
                businessMessageId, OutboxStatus.SENT.value(), 100);
        if (records == null || records.isEmpty()) {
            return false;
        }
        OutboxStatus target = stateMachine.transit(OutboxStatus.SENT, OutboxEvent.CLIENT_ACK);
        boolean any = false;
        for (ImOutboxPo record : records) {
            if (record == null || record.getId() == null) {
                continue;
            }
            if (Boolean.TRUE.equals(outboxDubboService.modifyStatus(record.getId(), target.value(), record.getAttempts()))) {
                any = true;
            }
        }
        return any;
    }

    @Override
    public boolean claimForRecovery(Long outboxId, Long shardKey, long dueBeforeEpochMs, long leaseUntilEpochMs) {
        if (outboxId == null) {
            return false;
        }
        // DB 侧条件更新原子领取：仅 PENDING 且 next_try_time 仍陈旧才领到并续租。
        // 并发多实例只有一个能领到同一条记录，跨实例彻底消除重复投递。
        return outboxDubboService.claimForRecovery(
                outboxId, shardKey, OutboxStatus.PENDING.value(), dueBeforeEpochMs, leaseUntilEpochMs);
    }

    @Override
    public List<ImOutboxPo> recoverPending(long dueBeforeEpochMs, int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 1000));
        // 走 DB 侧 (status, next_try_time) 索引，只取到期/陈旧记录、按时间升序，避免全量捞 PENDING + 应用层过滤
        List<ImOutboxPo> records = outboxDubboService.queryRecoverable(
                OutboxStatus.PENDING.value(), dueBeforeEpochMs, safeLimit);
        return records == null ? List.of() : records;
    }

    /**
     * 读取当前记录并按状态机规则更新状态。
     *
     * @param outboxId           Outbox 主键 ID
     * @param nextStateSupplier  下一个状态计算函数
     * @param attempts           尝试次数
     * @param nextTryAt          下次重试时间戳
     * @param reason             失败原因
     */
    private void updateById(Long outboxId,
                            Long shardKey,
                            java.util.function.Function<OutboxStatus, OutboxStatus> nextStateSupplier,
                            int attempts,
                            Long nextTryAt,
                            String reason) {
        if (outboxId == null) {
            return;
        }
        // 带 shard_key 走单分片精确路由；缺失时回退全分片(仅极端兜底)
        ImOutboxPo original = shardKey != null
                ? outboxDubboService.queryOneByShard(outboxId, shardKey)
                : outboxDubboService.queryOne(outboxId);
        if (original == null) {
            return;
        }
        OutboxStatus current = OutboxStatus.from(original.getOutboxStatus());
        OutboxStatus next = nextStateSupplier.apply(current);
        // update 仅承载待改列（不含 id）：id + shard_key 走 WHERE 精确路由
        ImOutboxPo update = new ImOutboxPo()
                .setOutboxStatus(next.value())
                .setAttempts(Math.max(0, attempts));
        if (nextTryAt != null) {
            update.setNextTryTime(LocalDateTime.ofInstant(Instant.ofEpochMilli(nextTryAt), ZoneOffset.UTC));
        }
        if (StringUtils.hasText(reason)) {
            String trimmed = reason.length() > 1024 ? reason.substring(0, 1024) : reason;
            update.setLastError(trimmed);
        }
        if (shardKey != null) {
            outboxDubboService.modifyByShard(update, outboxId, shardKey);
        } else {
            update.setId(outboxId);
            outboxDubboService.modify(update);
        }
        if (next == OutboxStatus.DLX) {
            log.warn("outbox 进入死信: event=message.outbox action=dead-letter status=failed outboxId={} messageId={} attempts={} reason={}",
                    outboxId, original.getMessageId(), attempts, update.getLastError());
        }
    }

    /**
     * 解析必须为雪花 ID 的字符串参数，避免把脏数据写入数据库。
     */
    private Long parseRequiredLong(String value, String fieldName) {
        Long parsed = parseOptionalLong(value);
        if (parsed == null) {
            throw new IllegalArgumentException(fieldName + " 必须是有效的 Long ID");
        }
        return parsed;
    }

    private Long parseOptionalLong(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException ex) {
            log.warn("忽略非法 ID: event=message.outbox action=parse-id status=skipped value={}", value);
            return null;
        }
    }
}
