package com.xy.lucky.message.message.outbox;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Outbox 状态机的幂等、终态吸收与合法迁移契约。 */
class OutboxStateMachineTest {

    private final OutboxStateMachine stateMachine = new OutboxStateMachine();

    @Test
    void duplicateAndOutOfOrderConfirmMustNotRegressState() {
        assertThat(stateMachine.transit(OutboxStatus.SENT, OutboxEvent.BROKER_ACK))
                .isEqualTo(OutboxStatus.SENT);
        assertThat(stateMachine.transit(OutboxStatus.DELIVERED, OutboxEvent.BROKER_NACK))
                .isEqualTo(OutboxStatus.DELIVERED);
        assertThat(stateMachine.transit(OutboxStatus.DLX, OutboxEvent.BROKER_ACK))
                .isEqualTo(OutboxStatus.DLX);
    }

    @Test
    void normalLifecycleMustReachDeliveredAndRetryExhaustionMustReachDlx() {
        OutboxStatus pending = stateMachine.transit(null, OutboxEvent.CREATE);
        OutboxStatus sent = stateMachine.transit(pending, OutboxEvent.BROKER_ACK);
        OutboxStatus delivered = stateMachine.transit(sent, OutboxEvent.CLIENT_ACK);

        assertThat(pending).isEqualTo(OutboxStatus.PENDING);
        assertThat(sent).isEqualTo(OutboxStatus.SENT);
        assertThat(delivered).isEqualTo(OutboxStatus.DELIVERED);
        assertThat(stateMachine.transit(OutboxStatus.PENDING, OutboxEvent.RETRY_EXHAUSTED))
                .isEqualTo(OutboxStatus.DLX);
    }
}
