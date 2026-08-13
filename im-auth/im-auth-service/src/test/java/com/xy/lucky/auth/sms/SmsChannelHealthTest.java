package com.xy.lucky.auth.sms;

import com.xy.lucky.auth.config.SmsCodeProperties;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 渠道熔断状态机:连续失败开路 → 打开期拒绝 → 到期半开放一 → 探测成败决定闭合/重开。
 */
class SmsChannelHealthTest {

    private SmsChannelHealth health(int threshold, Duration openDuration) {
        SmsCodeProperties props = new SmsCodeProperties();
        props.getSend().setBreakerFailureThreshold(threshold);
        props.getSend().setBreakerOpenDuration(openDuration);
        return SmsChannelRouterTest.health(props);
    }

    @Test
    void opensAfterConsecutiveFailuresAndRejects() {
        SmsChannelHealth health = health(3, Duration.ofMinutes(1));

        health.recordFailure("aliyun", 10);
        health.recordFailure("aliyun", 10);
        assertThat(health.allowRequest("aliyun")).isTrue();   // 未达阈值

        health.recordFailure("aliyun", 10);                   // 第 3 次 → 开路
        assertThat(health.isOpen("aliyun")).isTrue();
        assertThat(health.allowRequest("aliyun")).isFalse();
    }

    @Test
    void successResetsConsecutiveFailures() {
        SmsChannelHealth health = health(3, Duration.ofMinutes(1));

        health.recordFailure("aliyun", 10);
        health.recordFailure("aliyun", 10);
        health.recordSuccess("aliyun", 10);                   // 归零
        health.recordFailure("aliyun", 10);
        health.recordFailure("aliyun", 10);
        assertThat(health.allowRequest("aliyun")).isTrue();   // 仍未达 3 连败
    }

    @Test
    void halfOpenAllowsSingleProbeThenCloseOnSuccess() throws Exception {
        SmsChannelHealth health = health(1, Duration.ofMillis(30));

        health.recordFailure("aliyun", 10);                   // 开路
        assertThat(health.allowRequest("aliyun")).isFalse();

        Thread.sleep(50);                                     // 打开时长到期 → 半开
        assertThat(health.allowRequest("aliyun")).isTrue();   // 探测名额只有一个
        assertThat(health.allowRequest("aliyun")).isFalse();

        health.recordSuccess("aliyun", 10);                   // 探测成功 → 闭合
        assertThat(health.allowRequest("aliyun")).isTrue();
        assertThat(health.isOpen("aliyun")).isFalse();
    }

    @Test
    void halfOpenProbeFailureReopens() throws Exception {
        SmsChannelHealth health = health(1, Duration.ofMillis(30));

        health.recordFailure("aliyun", 10);
        Thread.sleep(50);
        assertThat(health.allowRequest("aliyun")).isTrue();   // 半开探测

        health.recordFailure("aliyun", 10);                   // 探测失败 → 重开
        assertThat(health.allowRequest("aliyun")).isFalse();
    }

    @Test
    void channelsAreIsolated() {
        SmsChannelHealth health = health(1, Duration.ofMinutes(1));

        health.recordFailure("aliyun", 10);
        assertThat(health.allowRequest("aliyun")).isFalse();
        assertThat(health.allowRequest("tencent")).isTrue();  // 互不影响
    }
}
