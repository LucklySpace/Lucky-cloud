package com.xy.lucky.message.message.offline;

/**
 * 待批量入库的离线消息项：一个收件人 + 其对应的离线记录。
 *
 * @param userId 收件人 ID
 * @param record 离线消息记录（payload 已按该收件人构建）
 */
public record PendingOfflineMessage(String userId, OfflineMessageRecord record) {
}
