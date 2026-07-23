package com.xy.lucky.live.util;

/**
 * id 解析：字符串雪花 id → {@link Long}，空/非数值一律返回 {@code null}（不抛异常，调用方按 null 兜底）。
 * 通话链路里 userId/groupId 都以字符串传递，落库/鉴权前统一走这里，避免各处重复写 try-catch。
 */
public final class LiveIds {

    private LiveIds() {
    }

    public static Long parseLongOrNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
