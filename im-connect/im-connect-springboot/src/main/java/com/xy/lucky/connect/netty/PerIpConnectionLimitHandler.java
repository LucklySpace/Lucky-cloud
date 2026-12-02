package com.xy.lucky.connect.netty;

import com.xy.lucky.connect.config.LogConstant;
import com.xy.lucky.connect.config.properties.NettyProperties;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;

/**
 * 过载保护：每来源 IP 的并发连接数 + 新建连接速率护栏（放在全局连接护栏 {@link ConnectionLimitHandler}
 * 之后、握手/鉴权之前）。防单 IP（或少量 IP）连接洪水耗尽 fd/内存。
 * <p>
 * <b>与边缘的分工</b>：一旦前置 Nginx/CDN，Netty 的 remoteAddress 变成回源地址（环回/内网），
 * 无法辨别真实客户端 IP——此时每 IP 治理以边缘 {@code limit_conn/limit_req} 为权威，本层对
 * <b>环回地址自动放行</b>（见 {@link #isLoopback}）。因此本层主要在<b>直连(未经反代)</b>场景生效，
 * 是边缘的纵深兜底。两项阈值默认 0（关闭），与 {@link NettyProperties#getMaxConnections()} 同约定。
 * <p>
 * 内存安全：跟踪表按 {@link NettyProperties#getMaxTrackedIps()} 封顶（distinct 源 IP 超限=疑似伪源洪水，
 * 新 IP 直接拒绝，避免跟踪表本身被打成内存 DoS）。条目回收与具体开了哪个子项<b>无关</b>：只要被跟踪就挂
 * closeFuture，并发归零且速率窗口已过期即回收；窗口未过期的空闲条目（连接秒断的速率攻击）由跟踪表触顶时的
 * 节流扫描回收——否则仅开速率子项时条目只增不减，触顶后所有新 IP 恒被拒。竞态下只会
 * 轻微少计（放行），绝不会误拒合法连接（fail-open）。计数只在 channelActive 生效，随后从 pipeline 移除。
 */
@Slf4j(topic = LogConstant.Netty)
@Component
@ChannelHandler.Sharable
@RequiredArgsConstructor
public class PerIpConnectionLimitHandler extends ChannelInboundHandlerAdapter {

    private final NettyProperties nettyProperties;

    private final ConcurrentHashMap<String, IpCounter> counters = new ConcurrentHashMap<>();
    private final AtomicLong rejected = new AtomicLong();

    /** 单 IP 计数：active=并发连接数；windowSecond/windowCount=固定 1 秒窗口的新建计数（写在 per-IP 锁内）。 */
    private static final class IpCounter {
        final AtomicInteger active = new AtomicInteger();
        volatile long windowSecond;
        int windowCount;

        /** 无在途连接且速率窗口已过去 → 条目可回收（不会丢掉仍在计数的窗口）。 */
        boolean idleAt(long nowSec) {
            return active.get() <= 0 && windowSecond < nowSec;
        }
    }

    /** 触顶扫描节流：至多每秒一次，扫描代价 O(maxTrackedIps) 不会被每个新连接放大。 */
    private final AtomicLong lastSweepSecond = new AtomicLong();

    /** 秒级时钟（可注入，供测试推进速率窗口）。 */
    private LongSupplier secondsClock = () -> System.currentTimeMillis() / 1000L;

    @Override
    public void channelActive(ChannelHandlerContext ctx) {
        // 主开关(与 pipeline 插入同源)：关闭或两项阈值均不限制时直接放行
        if (!nettyProperties.isPerIpLimitEnabled()) {
            passThrough(ctx);
            return;
        }
        int maxPerIp = nettyProperties.getMaxConnectionsPerIp();
        int maxNewPerSec = nettyProperties.getMaxNewConnectionsPerIpPerSecond();
        if (maxPerIp <= 0 && maxNewPerSec <= 0) {
            passThrough(ctx);
            return;
        }

        String ip = clientIp(ctx);
        if (ip == null || isLoopback(ip)) {
            // 处于反代之后（回源=环回/本机）：每 IP 由边缘权威治理，本层放行
            passThrough(ctx);
            return;
        }

        long nowSec = secondsClock.getAsLong();
        IpCounter counter = counters.get(ip);
        if (counter == null) {
            if (counters.size() >= nettyProperties.getMaxTrackedIps() && !sweepIdle(nowSec)) {
                reject(ctx, ip, "tracked-ips-overflow"); // distinct IP 过多，疑似伪源洪水
                return;
            }
            counter = counters.computeIfAbsent(ip, k -> new IpCounter());
        }

        // 新建速率：固定 1 秒窗口（per-IP 锁，低争用）
        if (maxNewPerSec > 0) {
            synchronized (counter) {
                if (counter.windowSecond != nowSec) {
                    counter.windowSecond = nowSec;
                    counter.windowCount = 0;
                }
                if (counter.windowCount >= maxNewPerSec) {
                    reject(ctx, ip, "new-conn-rate");
                    return;
                }
                counter.windowCount++;
            }
        }

        // 并发连接数：无论是否限并发都计数，条目回收依赖它归零
        int active = counter.active.incrementAndGet();
        if (maxPerIp > 0 && active > maxPerIp) {
            counter.active.decrementAndGet();
            reject(ctx, ip, "per-ip-concurrent");
            return;
        }
        final IpCounter bound = counter;
        final String boundIp = ip;
        // 连接关闭精确 -1；归零且窗口已过即回收条目（remove(k,v) 仅当仍是该对象，避免误删新条目）
        ctx.channel().closeFuture().addListener(f -> {
            bound.active.decrementAndGet();
            if (bound.idleAt(secondsClock.getAsLong())) {
                counters.remove(boundIp, bound);
            }
        });
        passThrough(ctx);
    }

    /**
     * 跟踪表触顶时回收「无在途连接且窗口已过」的空闲条目（每秒至多一次）。
     *
     * @return true 表示腾出了空间，可继续跟踪新 IP
     */
    private boolean sweepIdle(long nowSec) {
        long last = lastSweepSecond.get();
        if (last == nowSec || !lastSweepSecond.compareAndSet(last, nowSec)) {
            return counters.size() < nettyProperties.getMaxTrackedIps();
        }
        counters.entrySet().removeIf(e -> e.getValue().idleAt(nowSec));
        return counters.size() < nettyProperties.getMaxTrackedIps();
    }

    private void passThrough(ChannelHandlerContext ctx) {
        ctx.fireChannelActive();
        // 连接护栏只在建连时生效；移除本 handler 以节省每连接常驻内存（decrement 监听已挂 closeFuture）
        if (ctx.pipeline().context(this) != null) {
            ctx.pipeline().remove(this);
        }
    }

    private void reject(ChannelHandlerContext ctx, String ip, String reason) {
        long n = rejected.incrementAndGet();
        if (n <= 10 || n % 1000 == 0) {
            log.warn("每IP连接护栏拒绝: reason={}, ip={}, rejected={}", reason, ip, n);
        }
        ctx.close();
    }

    private String clientIp(ChannelHandlerContext ctx) {
        if (ctx.channel().remoteAddress() instanceof InetSocketAddress addr && addr.getAddress() != null) {
            return addr.getAddress().getHostAddress();
        }
        return null;
    }

    private boolean isLoopback(String ip) {
        try {
            return InetAddress.getByName(ip).isLoopbackAddress();
        } catch (Exception e) {
            return false;
        }
    }

    /** 累计拒绝数（监控/诊断）。 */
    public long getRejectedConnections() {
        return rejected.get();
    }

    /** 当前跟踪的 distinct IP 数（监控/诊断）。 */
    public int getTrackedIps() {
        return counters.size();
    }
}
