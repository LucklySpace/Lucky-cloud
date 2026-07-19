package com.xy.lucky.connect.limiter;

import com.xy.lucky.connect.config.LogConstant;
import com.xy.lucky.connect.config.properties.NettyProperties;
import io.netty.channel.Channel;
import io.netty.util.Attribute;
import io.netty.util.AttributeKey;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * 单连接上行消息级令牌桶频控（防刷 / DoS 就绪）。
 *
 * <p>现有防护只到连接数（{@code ConnectionLimitHandler}）与分片队列（{@code InboundMessageDispatcher}）
 * 粒度，缺按连接的消息速率上限：单个已鉴权连接可高频 flood 上行，填满其会话亲和分片的有界队列，
 * 令同分片其他用户被快速拒绝。此限流器为每条连接维护一个令牌桶，超频帧丢弃并回执 SEND_FAILED，
 * <b>不断连</b>（偶发突发不该断连）。</p>
 *
 * <p><b>零共享、零锁</b>：桶状态挂在 channel 的 {@link AttributeKey} 上。上行读（channelRead）对同一
 * channel 恒由其所属 Netty EventLoop 单线程串行触发，故桶的读改无需同步；令牌补充只做纳秒时间差算术，
 * O(1)、不阻塞 EventLoop。</p>
 */
@Slf4j(topic = LogConstant.Limiter)
@Component
public class UpstreamRateLimiter {

    /** 每连接令牌桶状态。仅在该 channel 的 EventLoop 线程内访问，故字段无需 volatile/atomic。 */
    private static final AttributeKey<Bucket> BUCKET_ATTR =
            AttributeKey.valueOf("im.connect.upstream.rate.bucket");

    /** 超频丢弃的采样日志间隔：首次 + 每 N 次记一条，避免日志本身被 flood 放大。 */
    private static final long LOG_SAMPLE_INTERVAL = 1000L;

    private static final double NANOS_PER_SECOND = 1_000_000_000.0;

    private final boolean enabled;
    private final double permitsPerSecond;
    private final double burstCapacity;

    @Autowired
    public UpstreamRateLimiter(NettyProperties nettyProperties) {
        this(nettyProperties.getMaxUpstreamMessagesPerSecond(), nettyProperties.getUpstreamMessageBurst());
    }

    /**
     * @param permitsPerSecond 令牌补充速率（条/秒）；{@code <= 0} 表示关闭频控。
     * @param burstCapacity    突发容量（桶上限）；{@code <= 0} 时回退为 {@code permitsPerSecond}（1 秒突发额度）。
     */
    public UpstreamRateLimiter(int permitsPerSecond, int burstCapacity) {
        this.enabled = permitsPerSecond > 0;
        this.permitsPerSecond = Math.max(0, permitsPerSecond);
        // 桶容量至少 1（否则永远无令牌），默认不小于每秒速率（允许 1 秒突发）。
        int burst = burstCapacity > 0 ? burstCapacity : permitsPerSecond;
        this.burstCapacity = Math.max(1, Math.max(burst, permitsPerSecond));
        if (this.enabled) {
            log.info("上行消息级频控已启用: rate={}条/秒, burst={}", (int) this.permitsPerSecond, (int) this.burstCapacity);
        }
    }

    /** 构造一个关闭态的限流器（放行一切），供测试与降级路径使用。 */
    public static UpstreamRateLimiter disabled() {
        return new UpstreamRateLimiter(0, 0);
    }

    public boolean isEnabled() {
        return enabled;
    }

    /**
     * 尝试为该连接的一次上行消息申请令牌。
     *
     * @return true 放行；false 超频（调用方应丢弃该帧并回执 SEND_FAILED，勿断连）。
     */
    public boolean tryAcquire(Channel channel) {
        if (!enabled || channel == null) {
            return true;
        }
        Attribute<Bucket> attr = channel.attr(BUCKET_ATTR);
        Bucket bucket = attr.get();
        long now = System.nanoTime();
        if (bucket == null) {
            // 新连接以满桶起步，避免首包因桶空被误伤。
            bucket = new Bucket(burstCapacity, now);
            attr.set(bucket);
        }
        boolean allowed = bucket.tryAcquire(permitsPerSecond, burstCapacity, now);
        if (!allowed) {
            long rejected = bucket.rejected();
            if (rejected == 1L || rejected % LOG_SAMPLE_INTERVAL == 0L) {
                log.warn("上行消息超频丢弃: 连接累计丢弃={}, rate={}条/秒, burst={}, remote={}",
                        rejected, (int) permitsPerSecond, (int) burstCapacity, channel.remoteAddress());
            }
        }
        return allowed;
    }

    /**
     * 令牌桶。非线程安全 —— 依赖「同一 channel 的上行读恒在其 EventLoop 单线程内」这一不变量。
     */
    static final class Bucket {

        private double tokens;
        private long lastRefillNanos;
        private long rejected;

        Bucket(double initialTokens, long nowNanos) {
            this.tokens = initialTokens;
            this.lastRefillNanos = nowNanos;
        }

        boolean tryAcquire(double permitsPerSecond, double capacity, long nowNanos) {
            long elapsed = nowNanos - lastRefillNanos;
            if (elapsed > 0L) {
                double refill = (elapsed / NANOS_PER_SECOND) * permitsPerSecond;
                if (refill > 0d) {
                    tokens = Math.min(capacity, tokens + refill);
                    lastRefillNanos = nowNanos;
                }
            }
            if (tokens >= 1.0d) {
                tokens -= 1.0d;
                return true;
            }
            rejected++;
            return false;
        }

        long rejected() {
            return rejected;
        }
    }
}
