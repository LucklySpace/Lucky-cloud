package com.xy.lucky.push.notify;

/**
 * 单渠道投递目标：编排层已按渠道把收件人解析成「该渠道能用的地址」。
 *
 * <p>{@code userId} 始终携带（便于渠道内部回查/落库/日志），{@code address} 是该渠道真正的收件标识：
 * PUSH/INBOX 用 userId、SMS 用手机号、EMAIL 用邮箱。渠道实现只认 {@code address}，不再关心它从哪来。</p>
 */
public record NotificationTarget(String userId, String address) {

    public static NotificationTarget of(String userId, String address) {
        return new NotificationTarget(userId, address);
    }
}
