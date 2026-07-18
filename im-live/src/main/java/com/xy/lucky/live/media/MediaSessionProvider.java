package com.xy.lucky.live.media;

/**
 * 媒体会话签发器。每种媒体后端（LiveKit / SRS）一个实现，
 * 由 {@link MediaSessionService} 按配置选中激活者。
 */
public interface MediaSessionProvider {

    /** 后端标识：{@code "livekit"} 或 {@code "srs"}，须与 {@link MediaSession#getProvider()} 一致。 */
    String provider();

    /**
     * 为某参与者在某房间签发媒体会话描述符。
     *
     * @param roomId      业务房间号（1:1 与多人同口径）
     * @param userId      参与者身份
     * @param displayName 显示名（可空）
     */
    MediaSession issue(String roomId, String userId, String displayName);
}
