package com.xy.lucky.message.message.outbox;

/**
 * Outbox 投递状态，需与 `im_outbox.status` 的短整型编码保持一致。
 */
public enum OutboxStatus {
    PENDING((short) 0),
    SENT((short) 1),
    DELIVERED((short) 2),
    FAILED((short) 3),
    DLX((short) 4);

    private final short value;

    OutboxStatus(short value) {
        this.value = value;
    }

    public short value() {
        return value;
    }

    public static OutboxStatus from(Short value) {
        if (value == null) {
            return null;
        }
        for (OutboxStatus status : values()) {
            if (status.value == value) {
                return status;
            }
        }
        throw new IllegalArgumentException("未知 Outbox 状态: " + value);
    }
}
