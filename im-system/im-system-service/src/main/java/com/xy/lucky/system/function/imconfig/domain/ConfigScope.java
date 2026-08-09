package com.xy.lucky.system.function.imconfig.domain;

/**
 * 配置可见范围（对齐主流 IM 的配置分层：服务端密钥 / 客户端功能位 / 双方共享策略）。
 *
 * <ul>
 *   <li>{@link #SERVER}：平台专用，<b>绝不下发客户端</b>（短信/地图凭证等）。默认值——拒绝下发的安全兜底。</li>
 *   <li>{@link #CLIENT}：客户端专用（UI 功能开关等），平台不据此鉴权。</li>
 *   <li>{@link #BOTH}：平台与客户端共享（平台强制、客户端据此展示，同源一份，避免两端漂移）。</li>
 * </ul>
 */
public enum ConfigScope {
    SERVER,
    CLIENT,
    BOTH;

    /** 是否对客户端可见（{@code CLIENT}/{@code BOTH}）：决定是否进 {@code im:config:client} 客户端快照。 */
    public boolean clientVisible() {
        return this == CLIENT || this == BOTH;
    }

    /** 宽松解析：空/非法一律回退 {@link #SERVER}（拒绝下发，永不因脏值把密钥误暴露给客户端）。 */
    public static ConfigScope parse(String value) {
        if (value == null) {
            return SERVER;
        }
        try {
            return ConfigScope.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException ignored) {
            return SERVER;
        }
    }
}
