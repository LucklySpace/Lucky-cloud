package com.xy.lucky.connect.netty.service;

/**
 * 每连接握手时<b>预编码一次</b>的路由续期 key，供心跳热路径复用，避免百万连接每轮心跳各产生临时 String/byte[]。
 *
 * <p>灰度期同时携带两套 key，由 {@link RouteHeartbeatBatcher} 按 write-mode 决定续期哪套：
 * <ul>
 *   <li>{@code legacyKey} = {@code im:user:{uid}}（旧 String 键，{@code EXPIRE} 续期）；</li>
 *   <li>{@code bucketKey} + {@code field} = {@code im:route:{bucket}} 的 uid 字段（新 Hash，{@code HEXPIRE} 续期）。</li>
 * </ul>
 */
public final class RouteHeartbeatKeys {

    private final byte[] legacyKey;
    private final byte[] bucketKey;
    private final byte[] field;

    public RouteHeartbeatKeys(byte[] legacyKey, byte[] bucketKey, byte[] field) {
        this.legacyKey = legacyKey;
        this.bucketKey = bucketKey;
        this.field = field;
    }

    public byte[] legacyKey() {
        return legacyKey;
    }

    public byte[] bucketKey() {
        return bucketKey;
    }

    public byte[] field() {
        return field;
    }
}
