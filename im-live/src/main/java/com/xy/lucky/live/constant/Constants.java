package com.xy.lucky.live.constant;

public final class Constants {
    /** 信令 WebSocket 路径；网关 Path=/live/** 路由到此，鉴权后 URI 被重写为该值。 */
    public static final String WS_PATH = "/live";

    /** leave 报文携带的离开原因（与 lucky-client 的 CallLeaveReason 逐字对齐）。 */
    public static final String REASON_HANGUP = "hangup";
    public static final String REASON_CANCEL = "cancel";
    public static final String REASON_REJECT = "reject";

    public static final String MSG_JOIN = "join";
    public static final String MSG_LEAVE = "leave";
    public static final String MSG_SIGNAL = "signal";
    public static final String MSG_UPDATE = "update";
    public static final String MSG_HEARTBEAT = "heartbeat";
    public static final String BODY_JOINED = "joined";
    public static final String BODY_LEFT = "left";
    public static final String BODY_HEARTBEAT_ACK = "heartbeat_ack";

    private Constants() {
    }
}