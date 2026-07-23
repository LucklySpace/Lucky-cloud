package com.xy.lucky.live.media;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 统一媒体会话描述符（当前仅 LiveKit 后端；SRS/WHIP-WHEP 链路已移除）。
 *
 * <p>加入房间时向客户端下发：{@code provider} 指明媒体后端，客户端据此选择对应的
 * {@code RtcProvider} 实现，再从 {@link #livekit} 取连接参数。保留 provider 字段
 * 作为未来更换媒体后端的协议接缝。</p>
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MediaSession {

    /** 媒体后端标识（当前恒为 {@code "livekit"}）。 */
    private String provider;

    /** 业务房间号（客户端用于本地关联，1:1 与多人同口径）。 */
    private String roomId;

    /** 参与者身份（通常为 userId）。 */
    private String identity;

    /** LiveKit 连接参数：客户端用 livekit-client 的 Room.connect(serverUrl, token)。 */
    private LiveKit livekit;

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class LiveKit {
        private String serverUrl;
        private String room;
        private String token;
        private long expiresAt;
    }
}
