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
 * <b>「块尾作废」不是自动成立的</b>：宕机靠进程消失兑现，而<b>存活实例被 rebalance 走归属</b>时，
 * 必须由归属方显式调用 {@link #evictAll()} 兑现（见 {@code UpstreamPartitionCoordinator.release}）——
 * 否则归属回来后旧段被复用，序号倒退。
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

    /**
     * 作废<b>全部</b>缓存段，使后续发号一律向权威计数器重新预留。
     *
     * <h3>为什么必须有</h3>
     * 缓存段有效的前提是「本实例<b>持续</b>拥有该会话」。归属被收走期间接管实例会预留更高的块并发号；
     * 若归属回来后本实例仍复用旧段，就会发出<b>比已发出的更小</b>的序号。序号是会话内唯一的顺序真相，
     * 倒退即永久乱序，且客户端游标已越过该值，补拉也拿不回来。故归属变更时必须作废。
     *
     * <h3>为什么是全量而非按分区</h3>
     * 上行分区按<b>会话键</b>（{@link com.xy.lucky.core.shard.ConversationKeyResolver}）计算，本缓存按
     * {@code sessionId} 键控，两根轴互不可推导，无法只作废某个分区的会话。作废的代价仅是块尾产生
     * <b>空洞</b>（本类已声明可接受）与下次发号多一次预留往返，而 rebalance 是低频事件，代价可忽略。
     * 方向上作废永远安全：任何重新预留都严格更高，只可能产生空洞，不可能倒退。
     */
    public void evictAll() {
        cache.clear();
    }

    public int blockSize() {
        return blockSize;
    }
}
