package com.xy.lucky.core.shard;

/**
 * 会话分区解析器：把 sessionId 稳定映射到固定分区号，作为消息链路水平分片的<b>统一路由基元</b>——
 * 上行队列分区、outbox 分片、会话亲和都以它为唯一口径，保证「同一会话恒落同一分区」。
 *
 * <h3>与 DB 表分片同轴（关键）</h3>
 * 现有 ShardingSphere 表分片是 {@code session_id % 256}。本解析器同样按 sessionId 取模，
 * 且当分区数 {@code N} 整除 {@link #TABLE_SHARDS}（如 256/128/64/32/16）时，
 * {@code partition = session_id % N = (session_id % 256) % N} —— 即一个分区干净地拥有一组表分片，
 * 实现「队列分区 ↔ 存储分片」的会话共置（无跨片、顺序一致）。<b>因此分区数务必取 256 的因子。</b>
 *
 * <p>无状态、确定性、可单测。sessionId 全程字符串（见雪花 ID 精度约定），数值优先按 Long 取模与表分片一致。
 */
public final class SessionPartitionResolver {

    /** 与 ShardingSphere 表分片数对齐（im_private_message/im_group_message 等 % 256）。 */
    public static final int TABLE_SHARDS = 256;

    private SessionPartitionResolver() {
    }

    /**
     * 计算 sessionId 的分区号。
     *
     * @param sessionId      会话 ID
     * @param partitionCount 分区总数（建议为 {@link #TABLE_SHARDS} 的因子）
     * @return 分区号，范围 {@code [0, partitionCount)}；partitionCount<=1 时恒为 0
     */
    public static int partitionOf(long sessionId, int partitionCount) {
        if (partitionCount <= 1) {
            return 0;
        }
        // floorMod：对负数/雪花 ID 稳定落在 [0, N)
        return Math.floorMod(sessionId, partitionCount);
    }

    /**
     * 字符串 sessionId 的分区号：数值优先按 Long 取模（与表分片一致口径），非数值退化为稳定哈希。
     */
    public static int partitionOf(String sessionId, int partitionCount) {
        if (sessionId == null || sessionId.isEmpty() || partitionCount <= 1) {
            return 0;
        }
        String trimmed = sessionId.trim();
        try {
            return partitionOf(Long.parseLong(trimmed), partitionCount);
        } catch (NumberFormatException e) {
            return Math.floorMod(trimmed.hashCode(), partitionCount);
        }
    }

    /**
     * 分区化命名：{@code base + "." + partition}，用于分区队列名 / 路由键，
     * 如 {@code im.message.upstream.queue.37}。两端（connect 生产、im-message 消费）必须用同一函数生成。
     */
    public static String partitionedName(String base, int partition) {
        return base + "." + partition;
    }
}
