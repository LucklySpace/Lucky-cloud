package com.xy.lucky.core.enums;

/**
 * 「已知设备槽」存储的灰度迁移档位：从旧 SET 键 {@code im:sync:slots:{uid}} 迁到 Hash 分桶 {@code im:sync:slots:bucket:{n}}
 * （field=uid，value=逗号连接的组名集，字段级 TTL）。
 *
 * <p><b>跨服务共用一个档位</b>：写方 im-connect（{@code LoginProcess}）与读方 im-message（{@code DeviceSyncStore}）
 * 读同名配置 {@code lucky.im.sync.slots.store-mode}，须部署相同值。加设备组是<b>幂等并集</b>（Lua 原子 union，
 * 无需 CAS）——比 route 简单，故只用一个三档枚举即可覆盖读写两侧：
 * <ol>
 *   <li>{@link #SET_ONLY}（默认）——只读写旧 SET，行为零变化；</li>
 *   <li>{@link #DUAL}——双写（旧 SET + 新桶）；读<b>先桶后旧 SET 回退</b>；</li>
 *   <li>{@link #HASH_ONLY}——只读写分桶 Hash；旧 SET 靠 30 天 TTL 自然排空。</li>
 * </ol>
 * 灰度顺序（两侧同步推进）：{@code SET_ONLY → DUAL}（跑满一个登录周期让桶写满）{@code → HASH_ONLY}。
 * <b>切勿在读方仍 SET_ONLY 时把写方直接跳到 HASH_ONLY</b>（旧 SET 停写、读方读不到 → 回退全扇出，虽不丢消息但失去精确扇出）。
 */
public enum SyncSlotsStoreMode {

    SET_ONLY,
    DUAL,
    HASH_ONLY;

    /** 是否写旧 SET 键。 */
    public boolean writesLegacy() {
        return this == SET_ONLY || this == DUAL;
    }

    /** 是否写分桶 Hash。 */
    public boolean writesHash() {
        return this == DUAL || this == HASH_ONLY;
    }

    /** 读是否走分桶 Hash。 */
    public boolean readsHash() {
        return this == DUAL || this == HASH_ONLY;
    }

    /** 桶 miss 时是否回退旧 SET（仅 {@link #DUAL} 过渡期需要）。 */
    public boolean fallbackToLegacy() {
        return this == DUAL;
    }
}
