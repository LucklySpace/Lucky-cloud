package com.xy.lucky.auth.sms;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 投递 Worker 纯函数:指数退避与手机号脱敏。
 */
class SmsSendWorkerTest {

    @Test
    void backoffGrowsExponentially() {
        Duration base = Duration.ofSeconds(5);
        assertThat(SmsSendWorker.backoffFor(base, 1)).isEqualTo(Duration.ofSeconds(5));
        assertThat(SmsSendWorker.backoffFor(base, 2)).isEqualTo(Duration.ofSeconds(10));
        assertThat(SmsSendWorker.backoffFor(base, 3)).isEqualTo(Duration.ofSeconds(20));
    }

    @Test
    void backoffShiftIsCapped() {
        // 位移封顶防溢出:第 100 轮也不会左移出 long
        assertThat(SmsSendWorker.backoffFor(Duration.ofSeconds(1), 100))
                .isEqualTo(Duration.ofSeconds(1024));
    }

    @Test
    void maskPhoneKeepsHeadAndTailOnly() {
        assertThat(SmsSendWorker.maskPhone("13800138000")).isEqualTo("138****8000");
        assertThat(SmsSendWorker.maskPhone("+8613800138000")).isEqualTo("+86****8000");
        assertThat(SmsSendWorker.maskPhone("123")).isEqualTo("***");
        assertThat(SmsSendWorker.maskPhone(null)).isEqualTo("***");
    }
}
