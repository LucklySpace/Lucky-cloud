package com.xy.lucky.connect.limiter;

import io.netty.channel.embedded.EmbeddedChannel;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link UpstreamRateLimiter} 单连接上行频控测试。
 * <p>令牌桶补充用注入的纳秒时钟做确定性验证（不依赖真实 sleep）；公开 API 侧用 EmbeddedChannel
 * 验证突发耗尽、超频拒绝、连接间隔离与关闭态放行。</p>
 */
class UpstreamRateLimiterTest {

    // ---- 令牌桶算法（确定性时钟）----

    @Test
    void bucket_startsFull_thenDeniesWhenDrained() {
        long t0 = 0L;
        UpstreamRateLimiter.Bucket bucket = new UpstreamRateLimiter.Bucket(10.0, t0);

        for (int i = 0; i < 10; i++) {
            assertThat(bucket.tryAcquire(10.0, 10.0, t0)).as("满桶前 10 次放行").isTrue();
        }
        assertThat(bucket.tryAcquire(10.0, 10.0, t0)).as("桶空后拒绝").isFalse();
        assertThat(bucket.rejected()).isEqualTo(1L);
    }

    @Test
    void bucket_refillsProportionallyToElapsedTime() {
        long t0 = 0L;
        UpstreamRateLimiter.Bucket bucket = new UpstreamRateLimiter.Bucket(10.0, t0);
        // 先抽干
        for (int i = 0; i < 10; i++) {
            bucket.tryAcquire(10.0, 10.0, t0);
        }
        assertThat(bucket.tryAcquire(10.0, 10.0, t0)).isFalse();

        // 0.5s @ 10/s → 恰好补 5 个令牌
        long tHalf = t0 + 500_000_000L;
        int allowed = 0;
        for (int i = 0; i < 10; i++) {
            if (bucket.tryAcquire(10.0, 10.0, tHalf)) {
                allowed++;
            }
        }
        assertThat(allowed).as("半秒后恢复 5 个令牌").isEqualTo(5);
    }

    @Test
    void bucket_refillIsCappedAtCapacity() {
        long t0 = 0L;
        UpstreamRateLimiter.Bucket bucket = new UpstreamRateLimiter.Bucket(10.0, t0);
        for (int i = 0; i < 10; i++) {
            bucket.tryAcquire(10.0, 10.0, t0);
        }
        // 空闲 100s，令牌应封顶在容量 10 而非 1000（否则突发额度无上限）
        long tLong = t0 + 100_000_000_000L;
        int allowed = 0;
        for (int i = 0; i < 50; i++) {
            if (bucket.tryAcquire(10.0, 10.0, tLong)) {
                allowed++;
            }
        }
        assertThat(allowed).as("长时间空闲后仍封顶在容量").isEqualTo(10);
    }

    // ---- 公开 API（EmbeddedChannel，真实时钟但循环远短于补充间隔）----

    @Test
    void tryAcquire_allowsBurstThenDenies() {
        // rate=1/s、burst=3：紧凑循环内补充可忽略（微秒级 << 1 令牌），前 3 个放行、其余拒绝
        UpstreamRateLimiter limiter = new UpstreamRateLimiter(1, 3);
        EmbeddedChannel ch = new EmbeddedChannel();

        int allowed = 0;
        for (int i = 0; i < 20; i++) {
            if (limiter.tryAcquire(ch)) {
                allowed++;
            }
        }
        assertThat(allowed).as("突发额度耗尽后拒绝").isEqualTo(3);
    }

    @Test
    void tryAcquire_isolatesPerChannel() {
        UpstreamRateLimiter limiter = new UpstreamRateLimiter(1, 3);
        EmbeddedChannel a = new EmbeddedChannel();
        EmbeddedChannel b = new EmbeddedChannel();

        int allowedA = 0;
        int allowedB = 0;
        for (int i = 0; i < 10; i++) {
            if (limiter.tryAcquire(a)) {
                allowedA++;
            }
            if (limiter.tryAcquire(b)) {
                allowedB++;
            }
        }
        assertThat(allowedA).as("A 连接独立配额").isEqualTo(3);
        assertThat(allowedB).as("B 连接独立配额，不受 A 影响").isEqualTo(3);
    }

    @Test
    void disabledLimiter_allowsEverything() {
        UpstreamRateLimiter limiter = UpstreamRateLimiter.disabled();
        assertThat(limiter.isEnabled()).isFalse();
        EmbeddedChannel ch = new EmbeddedChannel();
        for (int i = 0; i < 10_000; i++) {
            assertThat(limiter.tryAcquire(ch)).isTrue();
        }
    }

    @Test
    void nonPositiveRate_disablesLimiter() {
        assertThat(new UpstreamRateLimiter(0, 10).isEnabled()).isFalse();
        assertThat(new UpstreamRateLimiter(-5, 10).isEnabled()).isFalse();
    }
}
