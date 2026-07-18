package com.xy.lucky.message.message.offline;

import lombok.Builder;

/**
 * 离线消息记录，描述单条离线待补发数据。
 *
 * @param offlineId   离线消息存储 ID（DB claim 补投用；Redis 兜底为 null）
 * @param messageId   业务消息 ID
 * @param messageType 消息类型编码
 * @param payload     序列化后的消息包体
 * @param lockToken   数据库 claim 锁令牌（补投成功后据此 ackByIds 释放；Redis 兜底为 null）
 */
@Builder(toBuilder = true)
public record OfflineMessageRecord(
        Long offlineId,
        Long messageId,
        Integer messageType,
        String payload,
        String lockToken
) {
}
