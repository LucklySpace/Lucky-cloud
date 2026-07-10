package com.xy.lucky.message.message.outbox;

import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.Map;

@Component
public class OutboxStateMachine {

    private final Map<OutboxStatus, Map<OutboxEvent, OutboxStatus>> transitions = new EnumMap<>(OutboxStatus.class);

    public OutboxStateMachine() {
        put(OutboxStatus.PENDING, OutboxEvent.BROKER_ACK, OutboxStatus.SENT);
        put(OutboxStatus.PENDING, OutboxEvent.BROKER_NACK, OutboxStatus.PENDING);
        put(OutboxStatus.PENDING, OutboxEvent.RETRY_EXHAUSTED, OutboxStatus.DLX);
        put(OutboxStatus.SENT, OutboxEvent.CLIENT_ACK, OutboxStatus.DELIVERED);
        put(OutboxStatus.SENT, OutboxEvent.BROKER_NACK, OutboxStatus.PENDING);
        put(OutboxStatus.SENT, OutboxEvent.RETRY_EXHAUSTED, OutboxStatus.DLX);
    }

    public OutboxStatus transit(OutboxStatus current, OutboxEvent event) {
        if (current == null) {
            return event == OutboxEvent.CREATE ? OutboxStatus.PENDING : OutboxStatus.FAILED;
        }
        // 未定义的迁移一律保持当前状态（幂等 + 容错）：
        // broker 的发布确认在重试/乱序下可能对同一 outboxId 重复触发 BROKER_ACK，
        // 若默认置 FAILED 会把已 SENT/DELIVERED 的记录误判为失败 → 误重投/误进 DLX。
        // 终态(DELIVERED/DLX)与幂等事件(如 SENT+BROKER_ACK)因此自然吸收为无操作。
        return transitions.getOrDefault(current, Map.of()).getOrDefault(event, current);
    }

    private void put(OutboxStatus from, OutboxEvent event, OutboxStatus to) {
        transitions.computeIfAbsent(from, ignored -> new EnumMap<>(OutboxEvent.class)).put(event, to);
    }
}
