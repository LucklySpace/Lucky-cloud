package com.xy.lucky.message.message.monitor;

import org.junit.jupiter.api.Test;

import static com.xy.lucky.message.message.monitor.MessageAlertDispatcher.Decision;
import static com.xy.lucky.message.message.monitor.MessageAlertDispatcher.decide;
import static org.assertj.core.api.Assertions.assertThat;

class MessageAlertDispatcherTest {

    private static final long COOLDOWN = 300_000L;

    @Test
    void firstDownAlertsImmediately() {
        assertThat(decide(true, false, 1_000L, 0L, COOLDOWN)).isEqualTo(Decision.ALERT);
    }

    @Test
    void sustainedDownSuppressedWithinCooldown() {
        assertThat(decide(true, true, 1_000L, 900L, COOLDOWN)).isEqualTo(Decision.SUPPRESS);
    }

    @Test
    void sustainedDownReAlertsAfterCooldown() {
        assertThat(decide(true, true, 400_000L, 0L, COOLDOWN)).isEqualTo(Decision.ALERT);
    }

    @Test
    void recoveryEmitsRecoverNotice() {
        assertThat(decide(false, true, 1_000L, 500L, COOLDOWN)).isEqualTo(Decision.RECOVER);
    }

    @Test
    void steadyHealthyEmitsNothing() {
        assertThat(decide(false, false, 1_000L, 0L, COOLDOWN)).isEqualTo(Decision.OK);
    }
}
