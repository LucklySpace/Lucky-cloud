package com.xy.lucky.rpc.api.message;

/**
 * 通知类别——决定下发给客户端的信令码，路由数据驱动（{@link #code()}），新增类别只加枚举。
 *
 * <p>参考通知中心分域设计：聊天消息走消息通道，其余业务/系统/管控/广播等通知走本通道。
 * 音视频、在线状态等有各自专用信令，不在此重复。
 */
public enum NotificationCategory {

    /** 业务通知（好友/群/会话变更等）——{@code BUSINESS_NOTIFICATION(903)}。 */
    BUSINESS(903),
    /** 系统通知（公告/维护/升级/登录提醒等）——{@code SYSTEM_NOTIFICATION(900)}。 */
    SYSTEM(900),
    /** 平台管控（封号/解封/风控等）——{@code MODERATION_ACTION(901)}。 */
    MODERATION(901),
    /** 全员广播——{@code BROADCAST_MESSAGE(1004)}。 */
    BROADCAST(1004),
    /** 自定义事件——默认走业务通道，供扩展。 */
    CUSTOM(903);

    private final int code;

    NotificationCategory(int code) {
        this.code = code;
    }

    /** 对应的客户端信令码（与 IMessageType 一致）。 */
    public int code() {
        return code;
    }
}
