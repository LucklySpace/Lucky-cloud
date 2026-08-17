package com.xy.lucky.core.enums;

/**
 * 在线路由表<b>读侧</b>灰度模式（im-message / im-live / im-gateway / im-auth 消费）。
 * 默认 {@link #STRING_ONLY} = 改造前行为，零变化。
 *
 * <p>切读顺序与写侧协调：写侧到 {@code DUAL_HASH_PRIMARY}（Hash 已是 CAS 权威）后，读侧才切 {@link #HASH_FIRST}；
 * 全程 {@link #HASH_FIRST} 都带「miss 回退旧 String 键」，接住尚未刷进 Hash 的存量路由（TTL 内心跳/登录自然补齐）。
 */
public enum RouteReadMode {

    /** 只读旧 String 键。改造前行为。 */
    STRING_ONLY(false, false),

    /** 先读 Hash 桶字段，miss 再回退旧 String 键。灰度切读态。 */
    HASH_FIRST(true, true),

    /** 只读 Hash 桶字段，不回退。切换完成态。 */
    HASH_ONLY(true, false);

    private final boolean readsHash;
    private final boolean fallbackToString;

    RouteReadMode(boolean readsHash, boolean fallbackToString) {
        this.readsHash = readsHash;
        this.fallbackToString = fallbackToString;
    }

    /** 是否读新 Hash 桶。 */
    public boolean readsHash() {
        return readsHash;
    }

    /** Hash miss 时是否回退旧 String 键。 */
    public boolean fallbackToString() {
        return fallbackToString;
    }
}
