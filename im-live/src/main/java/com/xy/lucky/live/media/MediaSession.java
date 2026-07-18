package com.xy.lucky.live.media;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

/**
 * 统一媒体会话描述符。
 *
 * <p>无论后端选用 LiveKit 还是 SRS，加入房间时都向客户端下发同一形状的会话描述：
 * {@code provider} 指明媒体后端，客户端据此选择对应的 {@code RtcProvider} 实现，
 * 再从 {@link #livekit} 或 {@link #srs} 取具体连接参数。客户端对媒体后端无感。</p>
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MediaSession {

    /** 媒体后端标识：{@code "livekit"} 或 {@code "srs"}。 */
    private String provider;

    /** 业务房间号（客户端用于本地关联，1:1 与多人同口径）。 */
    private String roomId;

    /** 参与者身份（通常为 userId）。 */
    private String identity;

    /** provider=livekit 时非空。 */
    private LiveKit livekit;

    /** provider=srs 时非空。 */
    private Srs srs;

    /** LiveKit 连接参数：客户端用 livekit-client 的 Room.connect(serverUrl, token)。 */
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

    /**
     * SRS(WHIP/WHEP) 连接参数。
     * <p>SRS 无服务端房间/成员治理，谁订阅谁由 im-meet 房间花名册决定；SRS 只按流名转发。
     * 每个参与者的完整流名为 {@code {streamPrefix}-{userId}}，位于 SRS 应用 {@link #app} 下。
     * 客户端推流走 {@code {whipUrl}?app={app}&stream={streamPrefix}-{self}}，
     * 订阅某人走 {@code {whepUrl}?app={app}&stream={streamPrefix}-{other}}。</p>
     */
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class Srs {
        /** WHIP 推流基址（客户端追加 ?app=&stream=）。 */
        private String whipUrl;
        /** WHEP 拉流基址（客户端追加 ?app=&stream=）。 */
        private String whepUrl;
        /** SRS 应用名（如 live）。 */
        private String app;
        /** 流名前缀（一般为清洗后的 roomId），实际流名 = {streamPrefix}-{userId}。 */
        private String streamPrefix;
        /** ICE/TURN 配置，跨 NAT 必需。 */
        private List<IceServer> iceServers;
        private long expiresAt;
    }

    /** WebRTC ICE server 条目（STUN/TURN）。 */
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class IceServer {
        private List<String> urls;
        private String username;
        private String credential;
    }
}
