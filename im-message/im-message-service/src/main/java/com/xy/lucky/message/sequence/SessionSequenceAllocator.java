package com.xy.lucky.message.sequence;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * 会话消息序号<b>本地化</b>分配器（Leaf-segment / HiLo 段式）。
 *
 * <h3>解决什么</h3>
 * 原实现每条消息一次 Redis {@code INCR} 发号（每消息一次网络往返），是亿级流量下的热路径瓶颈。
 * 本分配器一次向 Redis 原子预留一段长 {@code blockSize} 的连续序号块，之后在<b>内存</b>里顺序发放，
 * 把发号成本摊薄为 {@code 1/blockSize} 次 Redis 往返。
 *
 * <h3>正确性（含 rebalance / 故障转移）</h3>
 * <ul>
 *   <li><b>互斥</b>：每次预留是 Redis {@code INCRBY} 原子推进，任意两次预留得到的块<b>严格不相交</b>——
 *       即便两个实例因成员视图短暂不一致同时认为自己拥有某会话，各自预留的块也不会重号。</li>
 *   <li><b>单调</b>：同一会话后取的块严格更高；块内顺序发放。</li>
 *   <li><b>允许空洞</b>：实例宕机 / 分区被 rebalance 走时，块内未用完的尾部作废（Redis 高水位已推进），
 *       下一个持有者从更高处继续。序号用于排序与去重，<b>不要求连续</b>，空洞可接受。</li>
 * </ul>
 * {@code blockSize=1} 时退化为「每条一次 INCRBY」——与原逐条 {@code INCR} 语义完全一致（零风险默认）。
 * {@code blockSize>1} 才启用本地化，且<b>应与分区亲和（一分区一实例独占消费）配套</b>，
 * 使同一会话恒由同一实例发放，最大限度减少 rebalance 造成的序号空洞。
 *
 * <h3>内存与并发</h3>
 * 每会话一个 {@link Segment}，用<b>访问序 LRU</b> 有界缓存（超过 {@code maxSessions} 淘汰最久未用）防无界增长；
 * 被淘汰会话的块尾作废（空洞，可接受）。热点会话恒为最近使用不会被误淘汰。
 * {@code next} 在 {@code Segment} 上串行，{@code computeIfAbsent} 在同步 Map 上原子取段，故并发安全且单调。
 *
 * <p>纯逻辑、无基础设施依赖：预留动作经 {@link BlockReserver} 注入，可脱离 Redis 单测。
 */
public class SessionSequenceAllocator {

    /** 序号块预留：向权威计数器预留 step 长的块，返回块<b>上界（含）</b>；实现负责冷启动 baseline。 */
    @FunctionalInterface
    public interface BlockReserver {
        long reserveTop(long sessionId, boolean groupSession, int step);
    }

    private static final class Segment {
        long next = 1L;
        long ceiling = 0L; // next>ceiling 表示当前块已耗尽，需预留新块
    }

    private final BlockReserver reserver;
    private final int blockSize;
    private final Map<Long, Segment> cache;

    public SessionSequenceAllocator(BlockReserver reserver, int blockSize, int maxSessions) {
        this.reserver = Objects.requireNonNull(reserver, "reserver");
        this.blockSize = Math.max(1, blockSize);
        final int cap = Math.max(16, maxSessions);
        this.cache = Collections.synchronizedMap(new LinkedHashMap<Long, Segment>(256, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<Long, Segment> eldest) {
                return size() > cap;
            }
        });
    }

    /**
     * 取会话下一个单调序号。
     *
     * @param sessionId    会话 ID
     * @param groupSession 是否群会话（仅冷启动加载 DB baseline 时区分）
     * @return 新序号（>0）
     * @throws IllegalStateException 预留失败（权威计数器不可用或返回非法值）
     */
    public long next(long sessionId, boolean groupSession) {
        Segment seg = cache.computeIfAbsent(sessionId, k -> new Segment());
        synchronized (seg) {
            if (seg.next > seg.ceiling) {
                long top = reserver.reserveTop(sessionId, groupSession, blockSize);
                if (top <= 0L) {
                    throw new IllegalStateException("预留序号块失败: session=" + sessionId + ", top=" + top);
                }
                seg.next = top - blockSize + 1L;
                seg.ceiling = top;
            }
            return seg.next++;
        }
    }

    public int blockSize() {
        return blockSize;
    }
}
