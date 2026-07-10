package com.xy.lucky.core.shard;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.SortedSet;
import java.util.TreeSet;

/**
 * 分区归属分配器：把 {@code [0, partitionCount)} 的分区<b>确定性</b>地分给一组存活实例，
 * 是 im-message 有状态化（会话亲和）里「谁消费哪个分区」的唯一裁决口径。
 *
 * <h3>为什么用 Rendezvous(HRW) 哈希而非取模</h3>
 * 取模分配（{@code partition % memberCount}）在成员数变化时会<b>全量重排</b>（几乎每个分区都换主），
 * 对有状态消费是灾难。Rendezvous / Highest-Random-Weight 只在成员加入/退出时迁移
 * <b>约 1/M 的分区</b>（M=成员数），且退出成员的分区被其余成员均摊、其它分区<b>原地不动</b>——
 * 这正是 rebalance/故障转移要的「最小扰动」。
 *
 * <h3>裁决规则</h3>
 * 对每个分区 p，取所有成员中 {@code weight(member, p)} 最大者为主；权重相等时按成员 id 字典序取最小，
 * 保证<b>全体实例在相同成员视图下算出完全一致、互斥且全覆盖</b>的分配（无需中心协调）。
 * 成员视图由各实例从 Nacos 独立读取；短暂视图不一致的双主窗口由 Redisson 租约 fencing 兜住。
 *
 * <p>无状态、确定性、纯函数、可单测——不依赖任何基础设施。
 */
public final class PartitionAssignor {

    private PartitionAssignor() {
    }

    /**
     * 计算 {@code selfId} 在给定成员视图下应拥有的分区集合（升序）。
     *
     * @param partitionCount 分区总数
     * @param selfId         本实例稳定标识（须与 members 中的元素同口径，如 host:port）
     * @param members        当前存活成员标识列表（顺序无关，允许含 selfId）
     * @return 本实例应拥有的分区号，升序；当 selfId 不在 members 中或入参非法时返回空集
     */
    public static SortedSet<Integer> assign(int partitionCount, String selfId, List<String> members) {
        TreeSet<Integer> owned = new TreeSet<>();
        if (partitionCount <= 0 || selfId == null || members == null || members.isEmpty()) {
            return owned;
        }
        for (int p = 0; p < partitionCount; p++) {
            if (selfId.equals(ownerOf(p, members))) {
                owned.add(p);
            }
        }
        return owned;
    }

    /**
     * 裁决单个分区的归属成员：权重最大者胜，权重相等按成员 id 字典序取最小（确定性 tie-break）。
     *
     * @return 归属成员 id；members 为空/全 null 时返回 {@code null}
     */
    public static String ownerOf(int partition, List<String> members) {
        String best = null;
        long bestWeight = 0L;
        for (String m : members) {
            if (m == null) {
                continue;
            }
            long w = weight(m, partition);
            if (best == null
                    || Long.compareUnsigned(w, bestWeight) > 0
                    || (w == bestWeight && m.compareTo(best) < 0)) {
                best = m;
                bestWeight = w;
            }
        }
        return best;
    }

    /**
     * 成员与分区的联合权重：FNV-1a(member) 与分区哈希异或后过 murmur3 finalizer，
     * 得到分布均匀、成员/分区双向敏感的 64 位分值。
     */
    static long weight(String member, int partition) {
        long memberHash = fnv1a64(member);
        long partitionHash = fmix64(partition + 1L);
        return fmix64(memberHash ^ partitionHash);
    }

    private static long fnv1a64(String s) {
        long h = 0xcbf29ce484222325L;
        for (byte b : s.getBytes(StandardCharsets.UTF_8)) {
            h ^= (b & 0xffL);
            h *= 0x100000001b3L;
        }
        return h;
    }

    /** murmur3 64 位 finalizer（splitmix 风格），把任意 long 打散成均匀分布。 */
    private static long fmix64(long h) {
        h ^= (h >>> 33);
        h *= 0xff51afd7ed558ccdL;
        h ^= (h >>> 33);
        h *= 0xc4ceb9fe1a85ec53L;
        h ^= (h >>> 33);
        return h;
    }
}
