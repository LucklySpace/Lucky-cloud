package com.xy.lucky.logging.store;

import com.xy.lucky.rpc.api.logging.enums.LogLevel;

import java.time.LocalDateTime;

/**
 * 日志检索条件(后端无关)。含 {@code traceId} 以支持「按链路钻取」——一条 traceId 串起跨服务全链路日志。
 */
public record LogQuery(
        String module,
        String service,
        String env,
        LogLevel level,
        String traceId,
        String keyword,
        LocalDateTime start,
        LocalDateTime end,
        int page,
        int size
) {
    /** 起始时间兜底(null → 纪元)。 */
    public LocalDateTime startOrEpoch() {
        return start != null ? start : LocalDateTime.of(1970, 1, 1, 0, 0);
    }

    /** 结束时间兜底(null → 现在)。 */
    public LocalDateTime endOrNow() {
        return end != null ? end : LocalDateTime.now();
    }

    public int pageOrDefault() {
        return Math.max(page, 1);
    }

    public int sizeOrDefault() {
        return Math.max(size, 10);
    }
}
