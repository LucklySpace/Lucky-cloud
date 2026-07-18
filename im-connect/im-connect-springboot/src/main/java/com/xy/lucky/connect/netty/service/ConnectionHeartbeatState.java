package com.xy.lucky.connect.netty.service;

/** 每连接只保留一份心跳热路径数据，避免每轮心跳重复编码 Redis key 和解析 JWT。 */
public final class ConnectionHeartbeatState {

    private final byte[] routeKey;
    private volatile long tokenExpiresAtMillis;

    public ConnectionHeartbeatState(byte[] routeKey, long tokenExpiresAtMillis) {
        this.routeKey = routeKey;
        this.tokenExpiresAtMillis = tokenExpiresAtMillis;
    }

    public byte[] routeKey() {
        return routeKey;
    }

    public long tokenExpiresAtMillis() {
        return tokenExpiresAtMillis;
    }

    public void tokenExpiresAtMillis(long value) {
        tokenExpiresAtMillis = value;
    }
}
