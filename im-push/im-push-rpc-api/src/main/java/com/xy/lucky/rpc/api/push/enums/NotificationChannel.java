package com.xy.lucky.rpc.api.push.enums;

/**
 * 通知渠道（渠道无关的顶层维度）。
 *
 * <p>与设备级 {@link PushChannel}（APNS/FCM/厂商）分层：{@link #PUSH} 渠道内部再按 {@code PushChannel}
 * 做厂商路由；本枚举只区分「用什么触达用户」。新增渠道（如 WEBHOOK/微信）在此追加即可。</p>
 */
public enum NotificationChannel {

    /** 设备离线推送（内部按 PushChannel 走厂商）。 */
    PUSH,
    /** 短信。 */
    SMS,
    /** 邮件。 */
    EMAIL,
    /** 站内信（持久化，落 im_system_notice）。 */
    INBOX;

    public static NotificationChannel of(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return NotificationChannel.valueOf(value.trim().toUpperCase().replace('-', '_'));
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }
}
