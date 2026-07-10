package com.xy.lucky.message.message.offline;

import java.util.List;

/**
 * 离线消息服务，负责离线存储与补发。
 */
public interface OfflineMessageService {

    /**
     * 存储离线消息。
     *
     * @param userId  用户 ID
     * @param record  离线消息记录
     */
    void store(String userId, OfflineMessageRecord record);

    /**
     * 批量存储离线消息（群消息扇出到 N 个离线用户时使用）。
     * <p>逐条 {@link #store} 会产生 N 次发号 RPC + N 次写库 RPC；数据库实现应批量发号 + 批量入库。
     * 默认退化为逐条调用，保证非数据库实现（如 Redis 兜底）无需改动。
     *
     * @param items 待存储的 (用户, 记录) 列表
     */
    default void storeBatch(List<PendingOfflineMessage> items) {
        if (items == null || items.isEmpty()) {
            return;
        }
        for (PendingOfflineMessage item : items) {
            store(item.userId(), item.record());
        }
    }

    /**
     * 拉取离线消息。数据库实现会先 claim，待成功落入 outbox 后再 ack 删除。
     *
     * @param userId 用户 ID
     * @param max    最大拉取数量
     * @return 离线消息列表
     */
    List<OfflineMessageRecord> pull(String userId, int max);

    /**
     * 确认离线消息已经进入可靠投递链路。
     *
     * @param userId   用户 ID
     * @param records  待确认记录
     */
    default void ack(String userId, List<OfflineMessageRecord> records) {
    }

    /**
     * 客户端已确认收到业务消息后，按用户 + 消息 ID 清理对应离线记录。
     * <p>
     * 该确认与 {@link #ack(String, List)} 的 outbox 入链路确认不同：只有客户端 ACK
     * 后才删除离线记录，避免补发过程中 broker/outbox 成功但客户端未真正收到时永久丢失。
     *
     * @param userId    用户 ID
     * @param messageId 业务消息 ID
     */
    default void acknowledgeDelivered(String userId, String messageId) {
    }
}
