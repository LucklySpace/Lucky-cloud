package com.xy.lucky.rpc.api.risk.dto;

import java.io.Serializable;

/**
 * 面向被处罚用户本人的处罚视图：用于客户端「账号限制」页展示与发起申诉。
 * 只暴露用户自己有权知晓的字段，绝不含操作人、内部证据等审核侧信息。
 *
 * @param appealStatus 申诉状态 NONE/PENDING/APPROVED/REJECTED；仅 NONE 时客户端可发起申诉
 * @param expireTimeEpochMillis 到期毫秒；null 表示永久
 */
public record RiskPunishmentView(
        Long id,
        String punishmentType,
        String action,
        String reason,
        long startTimeEpochMillis,
        Long expireTimeEpochMillis,
        String appealStatus
) implements Serializable {
}
