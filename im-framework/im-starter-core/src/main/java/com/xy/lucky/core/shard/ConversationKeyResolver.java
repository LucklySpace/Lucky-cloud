package com.xy.lucky.core.shard;

/**
 * 会话键解析器：从上行消息的原始字段（fromId/toId/groupId）推导可在<b>连接边缘确定性计算</b>的「会话键」，
 * 并映射到上行队列分区。
 *
 * <h3>为什么不用 sessionId</h3>
 * 服务端 sessionId 是 DB 按 (fromId,toId)/groupId 查表得到的（{@code findSessionBySingleUsers}），
 * connect 边缘拿不到、也不宜为路由查库。故上行分区改用边缘可算的会话键：
 * 单聊 = 有序拼接双方 id（A↔B 同键），群聊 = groupId。同一会话恒落同一分区（消费亲和）。
 *
 * <p>注意：上行队列分区（按会话键）与存储分片（按 session_id）是<b>两根独立的轴</b>——
 * 前者用于消费负载均衡/亲和，后者用于存储共置；同一会话在两根轴上各自恒定，但分区号 ≠ 分片号。
 */
public final class ConversationKeyResolver {

    private ConversationKeyResolver() {
    }

    /** 单聊会话键：有序拼接双方 id，保证 A→B 与 B→A 得到同一键。 */
    public static String singleConversationKey(String userA, String userB) {
        String a = userA == null ? "" : userA.trim();
        String b = userB == null ? "" : userB.trim();
        return a.compareTo(b) <= 0 ? a + ":" + b : b + ":" + a;
    }

    /** 群聊会话键：groupId 本身。 */
    public static String groupConversationKey(String groupId) {
        return groupId == null ? "" : groupId.trim();
    }

    /** 单聊分区号。 */
    public static int singlePartition(String userA, String userB, int partitionCount) {
        return SessionPartitionResolver.partitionOf(singleConversationKey(userA, userB), partitionCount);
    }

    /** 群聊分区号。 */
    public static int groupPartition(String groupId, int partitionCount) {
        return SessionPartitionResolver.partitionOf(groupConversationKey(groupId), partitionCount);
    }
}
