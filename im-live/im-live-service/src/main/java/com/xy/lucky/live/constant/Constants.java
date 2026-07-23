package com.xy.lucky.live.constant;

public final class Constants {
    /** 信令 WebSocket 路径；网关 Path=/live/** 路由到此，鉴权后 URI 被重写为该值。 */
    public static final String WS_PATH = "/live";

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

    /**
     * 房间号命名（自描述，仅用于<b>定位</b>房间，绝不用于鉴权——能否入会由权威身份校验裁决）：
     * <ul>
     *   <li>1:1（私聊）：{@code call-p2p-<video|voice>-<uuid>}——看名即知私聊、视频/语音；</li>
     *   <li>群聊：{@code call-group-<groupId>-<uuid>}——看名即知群聊及所属群，uuid 保证每通唯一。</li>
     * </ul>
     * 前缀区分单聊/群聊，媒体类型仅作可读标签（不参与逻辑，权威 mediaType 在会话/帧里）。与客户端 {@code newP2PRoomId}/{@code newGroupRoomId} 逐字一致。
     */
    public static final String P2P_ROOM_PREFIX = "call-p2p-";
    public static final String GROUP_ROOM_PREFIX = "call-group-";

    /**
     * 从群房间号<b>定位</b>出 groupId（{@code call-group-<groupId>-<uuid>} 取 groupId 段；兼容历史 {@code call-group-<groupId>} 与裸 groupId）。
     * 注意：这只是「定位是哪个群」，是否放行仍须以此 groupId 向 im-database 查群成员身份（鉴权），房间号本身不构成凭证。
     */
    public static String groupIdOf(String roomId) {
        if (roomId == null) {
            return null;
        }
        String body = roomId.startsWith(GROUP_ROOM_PREFIX) ? roomId.substring(GROUP_ROOM_PREFIX.length()) : roomId;
        int dash = body.indexOf('-');
        return dash < 0 ? body : body.substring(0, dash);
    }

    private Constants() {
    }
}