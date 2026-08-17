package com.xy.lucky.core.enums;

/**
 * 在线路由表<b>写侧</b>灰度模式（仅 im-connect 消费）。默认 {@link #STRING_ONLY} = 改造前行为，零变化。
 *
 * <p>「primary」= 被 CAS 保护的权威库（读方当前读它，必须防并发登录/清理的 lost update）；
 * 「mirror」= best-effort 镜像同一份序列化字节（供下一步平滑切读、内存实测预热），不加 CAS。
 * 读方读什么，写侧 primary 就必须是什么——故 DUAL 显式区分 primary 是 String 还是 Hash。
 *
 * <p>灰度顺序：{@code STRING_ONLY → DUAL_STRING_PRIMARY(读仍旧) → DUAL_HASH_PRIMARY(读切 HASH_FIRST) → HASH_ONLY}。
 * 每步可独立回滚。旧 String 键在 {@code HASH_ONLY} 后靠路由 TTL 自然过期排空，无需批量删。
 */
public enum RouteWriteMode {

    /** 只写旧 String 键 {@code im:user:{uid}}。改造前行为。 */
    STRING_ONLY(true, false, false),

    /** 双写：primary=String（CAS，读来源），mirror=Hash（best-effort，预热）。 */
    DUAL_STRING_PRIMARY(true, true, false),

    /** 双写：primary=Hash（CAS，读来源），mirror=String（best-effort，供尚未切读的实例兜底）。 */
    DUAL_HASH_PRIMARY(true, true, true),

    /** 只写新 Hash 桶 {@code im:route:{bucket}}。切换完成态。 */
    HASH_ONLY(false, true, true);

    private final boolean writesString;
    private final boolean writesHash;
    private final boolean primaryIsHash;

    RouteWriteMode(boolean writesString, boolean writesHash, boolean primaryIsHash) {
        this.writesString = writesString;
        this.writesHash = writesHash;
        this.primaryIsHash = primaryIsHash;
    }

    /** 是否需要写/续期旧 String 键。 */
    public boolean writesString() {
        return writesString;
    }

    /** 是否需要写/续期新 Hash 桶字段。 */
    public boolean writesHash() {
        return writesHash;
    }

    /** CAS 权威库是否为 Hash（否则为 String）。 */
    public boolean primaryIsHash() {
        return primaryIsHash;
    }

    /** 是否存在镜像库（两库都写时，非 primary 的那个）。 */
    public boolean mirrorEnabled() {
        return writesString && writesHash;
    }
}
