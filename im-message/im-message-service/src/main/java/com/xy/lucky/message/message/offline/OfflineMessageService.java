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
     * 补投成功入 outbox 后释放这些离线记录的 DB claim（按 lockToken + offlineId 删除）。
     * <p>
     * 消除「claim 5min 过期后被重复 pull → 重复下发」的窗口：补投一旦持久化入 outbox（可靠投递已接管），
     * 离线记录即可删除。仅处理 DB claim 记录（含 offlineId/lockToken）；Redis 兜底记录必须保留到
     * 客户端 ACK，避免 pull 后、写 Outbox 前崩溃造成永久丢失，因此这里不会删除 Redis 记录。
     *
     * @param userId   用户 ID
     * @param records  刚补投成功的记录
     */
    default void ack(String userId, List<OfflineMessageRecord> records) {
    }

    /**
     * 客户端已确认收到业务消息后，按用户 + 消息 ID 清理对应离线记录。
     * <p>
     * 与 {@link #ack(String, List)} 不同：这是<b>客户端</b>真正收到后的清理，避免补发过程中
     * broker/outbox 成功但客户端未真正收到时永久丢失。
     *
     * @param userId    用户 ID
     * @param messageId 业务消息 ID
     */
    default void acknowledgeDelivered(String userId, String messageId) {
    }
}
