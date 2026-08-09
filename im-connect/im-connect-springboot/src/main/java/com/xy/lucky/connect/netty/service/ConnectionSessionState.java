package com.xy.lucky.connect.netty.service;

/**
 * 连接会话状态：把 userId/deviceType/clientIp/heartbeatState 四个 Channel Attribute
 * 合并为单一对象，每连接省 3 个 DefaultAttribute 的开销（30w 连接 ≈ 2-3GB 堆）。
 * 仅注册时构建一次，此后只读，无需同步。
 */
public final class ConnectionSessionState {

    private final String userId;
    private final String deviceType;
    private final String clientIp;
    private final ConnectionHeartbeatState heartbeatState;

    public ConnectionSessionState(String userId, String deviceType, String clientIp,
                                  ConnectionHeartbeatState heartbeatState) {
        this.userId = userId;
        this.deviceType = deviceType;
        this.clientIp = clientIp;
        this.heartbeatState = heartbeatState;
    }

    public String userId() {
        return userId;
    }

    public String deviceType() {
        return deviceType;
    }

    public String clientIp() {
        return clientIp;
    }

    public ConnectionHeartbeatState heartbeatState() {
        return heartbeatState;
    }
}
