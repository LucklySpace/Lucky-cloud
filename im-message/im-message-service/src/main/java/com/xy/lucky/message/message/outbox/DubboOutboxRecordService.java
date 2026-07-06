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
    public Long createPending(String messageId, String payload, String exchange, String routingKey) {
        Long businessMessageId = parseRequiredLong(messageId, "messageId");
        Long outboxId = messageRpcClients.getBizIdService().nextOutboxId();
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        ImOutboxPo po = new ImOutboxPo()
                .setId(outboxId)
                .setMessageId(businessMessageId)
                .setPayload(payload)
                .setExchange(exchange)
                .setRoutingKey(routingKey)
                .setAttempts(0)
                .setOutboxStatus(stateMachine.transit(null, OutboxEvent.CREATE).value())
                .setNextTryTime(now);
        if (!Boolean.TRUE.equals(outboxDubboService.create(po))) {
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
    public void markSent(Long outboxId, int attempts) {
        updateById(outboxId, current -> stateMachine.transit(current, OutboxEvent.BROKER_ACK), attempts, null, null);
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
    public void markPendingForRetry(Long outboxId, int attempts, long nextTryAt, String reason) {
        updateById(outboxId, current -> stateMachine.transit(current, OutboxEvent.BROKER_NACK), attempts, nextTryAt, reason);
    }

    /**
     * 标记记录进入死信状态。
     *
     * @param outboxId Outbox 主键 ID
     * @param attempts 当前尝试次数
     * @param reason   死信原因
     */
    @Override
    public void markDlx(Long outboxId, int attempts, String reason) {
        updateById(outboxId, current -> stateMachine.transit(current, OutboxEvent.RETRY_EXHAUSTED), attempts, null, reason);
    }

    /**
     * 根据业务消息 ID 标记已投递完成。
     *
     * @param messageId 业务消息 ID
     */
    @Override
    public boolean markDeliveredByMessageId(String messageId) {
        Long businessMessageId = parseOptionalLong(messageId);
        if (businessMessageId == null) {
            return false;
        }
        OutboxStatus target = stateMachine.transit(OutboxStatus.SENT, OutboxEvent.CLIENT_ACK);
        List<ImOutboxPo> records = outboxDubboService.queryByMessageIdAndStatus(
                businessMessageId,
                OutboxStatus.SENT.value(),
                1
        );
        if (records == null || records.isEmpty()) {
            return false;
        }
        ImOutboxPo record = records.get(0);
        return Boolean.TRUE.equals(outboxDubboService.modifyStatus(
                record.getId(),
                target.value(),
                record.getAttempts()
        ));
    }

    @Override
    public List<ImOutboxPo> recoverPending(int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 1000));
        List<ImOutboxPo> records = outboxDubboService.queryByStatus(OutboxStatus.PENDING.value(), safeLimit);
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
                            java.util.function.Function<OutboxStatus, OutboxStatus> nextStateSupplier,
                            int attempts,
                            Long nextTryAt,
                            String reason) {
        if (outboxId == null) {
            return;
        }
        ImOutboxPo original = outboxDubboService.queryOne(outboxId);
        if (original == null) {
            return;
        }
        OutboxStatus current = OutboxStatus.from(original.getOutboxStatus());
        OutboxStatus next = nextStateSupplier.apply(current);
        ImOutboxPo update = new ImOutboxPo()
                .setId(outboxId)
                .setOutboxStatus(next.value())
                .setAttempts(Math.max(0, attempts));
        if (nextTryAt != null) {
            update.setNextTryTime(LocalDateTime.ofInstant(Instant.ofEpochMilli(nextTryAt), ZoneOffset.UTC));
        }
        if (StringUtils.hasText(reason)) {
            String trimmed = reason.length() > 1024 ? reason.substring(0, 1024) : reason;
            update.setLastError(trimmed);
        }
        outboxDubboService.modify(update);
        if (next == OutboxStatus.DLX) {
            log.warn("outbox 进入 DLX: outboxId={}, messageId={}, attempts={}, reason={}",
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
            log.warn("忽略非法 Long ID: {}", value);
            return null;
        }
    }
}
