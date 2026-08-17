package com.xy.lucky.message.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 下行路由注册表进程内缓存配置（{@code RouteRegistryReader}）。
 *
 * <p>热路径（群聊/活跃会话）会在极短窗口内对相同在线用户反复读取 {@code im:user:{uid}} 路由，
 * 亿级/十亿级消息下这是 Redis 读放大的主源。此处用 Caffeine 短 TTL 正结果缓存把窗口内的重复读
 * 收敛为一次 Redis 读，命中即直接复用，与网关 {@code TokenAuthCache} 同思路。
 *
 * <p><b>默认关闭，开启前提 = 连接侧 route-miss 负反馈已具备。</b>缓存的正确性依赖「误投旧节点时连接侧回
 * {@code NO_ROUTE}」这一负反馈：编排器收到 NO_ROUTE 才会失效缓存并转离线兜底。当前 connect 侧的
 * {@code NO_ROUTE} 只覆盖节点宕机/队列不存在，节点存活但用户已不在该节点的投递会被静默丢弃——此时
 * TTL 窗口内命中陈旧路由的消息既不重投也不落离线，属于真实丢消息窗口。故在连接侧补齐「活节点用户不在 →
 * 回 NO_ROUTE」的负反馈之前，本缓存必须保持关闭；开启后 staleness ≤ ttlMs 且不丢消息。
 * 仅缓存「在线」正结果，离线（null）不缓存——避免刚上线用户被短暂误判离线。
 */
@Data
@Component
@ConfigurationProperties(prefix = "lucky.im.message.route-cache")
public class RouteRegistryCacheProperties {

    /**
     * 是否启用进程内路由缓存（<b>默认关</b>=每次读 Redis，行为与改造前一致）。
     * 开启前提见类注释：连接侧 route-miss 负反馈（活节点用户不在 → NO_ROUTE）已具备。
     */
    private boolean enabled = false;

    /**
     * 缓存 TTL（毫秒）：路由变更本地生效的延迟上限。默认 1500ms——足够吸收热路径的重复读，
     * 又短到让换节点/下线在 ~1.5s 内自然收敛。小于等于 0 视为关闭缓存。
     */
    private long ttlMs = 1500L;

    /** 缓存最大条目数（LRU 驱逐），约等于 TTL 窗口内活跃在线用户数上限。 */
    private long maxSize = 200_000L;
}
