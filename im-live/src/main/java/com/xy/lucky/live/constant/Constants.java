package com.xy.lucky.live.constant;

public final class Constants {
    /** 信令 WebSocket 路径；网关 Path=/live/** 路由到此，鉴权后 URI 被重写为该值。 */
    public static final String WS_PATH = "/live";

    /** leave 报文携带的离开原因——唯一权威定义见 {@link CallEndReason}，这里仅保留兼容别名。 */
    public static final String REASON_HANGUP = CallEndReason.HANGUP.wire();
    public static final String REASON_CANCEL = CallEndReason.CANCEL.wire();
    public static final String REASON_REJECT = CallEndReason.REJECT.wire();

    public static final String MSG_JOIN = "join";
    public static final String MSG_LEAVE = "leave";
    public static final String MSG_SIGNAL = "signal";
    public static final String MSG_UPDATE = "update";
    public static final String MSG_HEARTBEAT = "heartbeat";
    /** 服务端拒绝/失败帧（body 为具体原因，如 forbidden / media_session_failed）。 */
    public static final String MSG_ERROR = "error";
    public static final String BODY_JOINED = "joined";
    public static final String BODY_LEFT = "left";
    public static final String BODY_HEARTBEAT_ACK = "heartbeat_ack";

    private Constants() {
    }
}