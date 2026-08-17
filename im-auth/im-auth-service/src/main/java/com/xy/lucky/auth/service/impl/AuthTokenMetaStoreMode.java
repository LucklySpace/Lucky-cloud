package com.xy.lucky.auth.service.impl;

/**
 * 令牌 meta 存储的灰度迁移档位：从「每（用户,设备槽）一个 String 键」迁到「Hash 分桶 + 字段级 TTL」。
 *
 * <p>对标 {@code RouteWriteMode}/{@code RouteReadMode}，但 token meta <b>无 read-modify-write 竞争</b>
 * （每设备槽是独立值、last-writer-wins 即可），故不需要 route 的 CAS / primary / mirror 语义，
 * 三档足矣：
 * <ol>
 *   <li>{@link #STRING_ONLY}（默认）——只读写旧 String 键，行为与迁移前<b>完全一致、零变化</b>；</li>
 *   <li>{@link #DUAL}——双写；读<b>先桶后旧键回退</b>（预热桶 + 覆盖在飞刷新，安全切换）；</li>
 *   <li>{@link #HASH_ONLY}——只读写分桶 Hash；旧键靠 7 天 refresh TTL 自然排空，无需回填。</li>
 * </ol>
 * 灰度顺序：{@code STRING_ONLY → DUAL}（跑一个 refresh 周期让桶写满）{@code → HASH_ONLY}。
 */
public enum AuthTokenMetaStoreMode {

    STRING_ONLY,
    DUAL,
    HASH_ONLY;

    /** 是否写旧 String 键。 */
    public boolean writesString() {
        return this == STRING_ONLY || this == DUAL;
    }

    /** 是否写分桶 Hash。 */
    public boolean writesHash() {
        return this == DUAL || this == HASH_ONLY;
    }

    /** 读是否走分桶 Hash。 */
    public boolean readsHash() {
        return this == DUAL || this == HASH_ONLY;
    }

    /** 桶 miss 时是否回退旧 String 键（仅 {@link #DUAL} 过渡期需要）。 */
    public boolean fallbackToString() {
        return this == DUAL;
    }
}
