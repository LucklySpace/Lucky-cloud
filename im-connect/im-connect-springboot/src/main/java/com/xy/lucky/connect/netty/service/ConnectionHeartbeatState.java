package com.xy.lucky.connect.netty.service;

/** 每连接只保留一份心跳热路径数据，避免每轮心跳重复编码 Redis key、解析 JWT 和重复验签。 */
public final class ConnectionHeartbeatState {

    private final RouteHeartbeatKeys routeKeys;
    private volatile long tokenExpiresAtMillis;

    /**
     * 上次全量验签通过的 token 指纹（64-bit FNV-1a，仅用于识别 token 是否变化，非安全用途）。
     * 与 {@link #trustedTokenUserId}/{@link #lastFullValidationAtMillis} 一起支撑心跳「同 token 跳过验签」。
     */
    private volatile long trustedTokenFingerprint;
    private volatile String trustedTokenUserId;
    private volatile long lastFullValidationAtMillis;

    /**
     * 本连接登录写入路由时的时刻（epoch 毫秒；0=尚未登录）。心跳发现 Hash 侧路由字段缺失时，
     * 回填 driver 用它而非「回填时刻」，设备列表里的登录时间不因回填漂移。
     */
    private volatile long loginAtMillis;

    public ConnectionHeartbeatState(RouteHeartbeatKeys routeKeys, long tokenExpiresAtMillis) {
        this.routeKeys = routeKeys;
        this.tokenExpiresAtMillis = tokenExpiresAtMillis;
    }

    public RouteHeartbeatKeys routeKeys() {
        return routeKeys;
    }

    public long tokenExpiresAtMillis() {
        return tokenExpiresAtMillis;
    }

    public void tokenExpiresAtMillis(long value) {
        tokenExpiresAtMillis = value;
    }

    public long trustedTokenFingerprint() {
        return trustedTokenFingerprint;
    }

    public String trustedTokenUserId() {
        return trustedTokenUserId;
    }

    public long lastFullValidationAtMillis() {
        return lastFullValidationAtMillis;
    }

    public long loginAtMillis() {
        return loginAtMillis;
    }

    public void loginAtMillis(long value) {
        loginAtMillis = value;
    }

    /** 全量验签通过后登记可信缓存：后续同 token 在复验窗口内且未过期即走廉价路径。 */
    public void markTokenTrusted(long fingerprint, String userId, long validatedAtMillis, long expiresAtMillis) {
        this.trustedTokenFingerprint = fingerprint;
        this.trustedTokenUserId = userId;
        this.lastFullValidationAtMillis = validatedAtMillis;
        this.tokenExpiresAtMillis = expiresAtMillis;
    }
}
