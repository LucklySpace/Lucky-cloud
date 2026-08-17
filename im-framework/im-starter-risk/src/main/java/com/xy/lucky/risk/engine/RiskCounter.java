package com.xy.lucky.risk.engine;

public interface RiskCounter {

    /**
     * 原子累计一个风险事件涉及的全部窗口。同一 eventId 重复提交时只读取计数，不重复累计。
     */
    long[] incrementOnce(String eventId, java.util.List<String> keys, int[] windowSeconds);
}
