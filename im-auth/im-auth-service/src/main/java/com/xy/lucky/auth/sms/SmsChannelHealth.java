package com.xy.lucky.auth.sms;

import com.xy.lucky.auth.config.SmsCodeProperties;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 渠道健康度：按渠道统计成败 + 连续失败熔断（实例内存态）。
 *
 * <p>供应商故障往往不是全挂而是劣化——熔断的价值是让路由器<b>跳过</b>确定劣化的渠道，
 * 省掉每次发送都要在死渠道上白等一个超时。状态机三态：
 * <ul>
 *   <li>CLOSED：正常参与路由；连续失败达到阈值 → OPEN。</li>
 *   <li>OPEN：{@code breakerOpenDuration} 内不参与路由。</li>
 *   <li>半开：打开时长到期后放行<b>一次</b>探测（CAS 抢占，并发下只放一个）；
 *       成功 → CLOSED，失败 → 重新 OPEN。</li>
 * </ul>
 *
 * <p>刻意不做跨实例聚合与评分模型：当前量级下实例各自观测已足够收敛，
 * 引入集中评分需要额外一致性设施，收益不成比例。指标经 Micrometer 暴露
 * （{@code auth.sms.channel}），跨实例视角交给 Prometheus。
 */
@Component
public class SmsChannelHealth {

    private final SmsCodeProperties properties;
    private final MeterRegistry meterRegistry;
    private final Map<String, ChannelState> states = new ConcurrentHashMap<>();

    public SmsChannelHealth(SmsCodeProperties properties, ObjectProvider<MeterRegistry> meterRegistry) {
        this.properties = properties;
        this.meterRegistry = meterRegistry.getIfAvailable();
    }

    /**
     * 该渠道当前是否允许发送（CLOSED 或抢到半开探测名额）。
     */
    public boolean allowRequest(String channel) {
        ChannelState state = states.computeIfAbsent(channel, c -> new ChannelState());
        long openUntil = state.openUntilMillis;
        if (openUntil == 0L) {
            return true;
        }
        if (System.currentTimeMillis() < openUntil) {
            return false;
        }
        // 打开时长已到:CAS 抢半开探测名额,并发下只放一个请求去试
        return state.probing.compareAndSet(false, true);
    }

    public void recordSuccess(String channel, long elapsedMillis) {
        ChannelState state = states.computeIfAbsent(channel, c -> new ChannelState());
        state.consecutiveFailures.set(0);
        state.openUntilMillis = 0L;
        state.probing.set(false);
        record(channel, "ok", elapsedMillis);
    }

    public void recordFailure(String channel, long elapsedMillis) {
        ChannelState state = states.computeIfAbsent(channel, c -> new ChannelState());
        int failures = state.consecutiveFailures.incrementAndGet();
        Duration openDuration = properties.getSend().getBreakerOpenDuration();
        if (failures >= properties.getSend().getBreakerFailureThreshold() && !openDuration.isZero()) {
            state.openUntilMillis = System.currentTimeMillis() + openDuration.toMillis();
        }
        state.probing.set(false);
        record(channel, "fail", elapsedMillis);
    }

    /** 是否处于熔断打开状态（供路由器日志与测试观察）。 */
    public boolean isOpen(String channel) {
        ChannelState state = states.get(channel);
        return state != null && state.openUntilMillis > System.currentTimeMillis();
    }

    private void record(String channel, String outcome, long elapsedMillis) {
        if (meterRegistry == null) {
            return;
        }
        Timer.builder("auth.sms.channel")
                .description("SMS channel send latency by outcome")
                .tag("channel", channel)
                .tag("outcome", outcome)
                .register(meterRegistry)
                .record(Duration.ofMillis(elapsedMillis));
    }

    private static final class ChannelState {
        final AtomicInteger consecutiveFailures = new AtomicInteger();
        final AtomicBoolean probing = new AtomicBoolean();
        volatile long openUntilMillis;
    }
}
