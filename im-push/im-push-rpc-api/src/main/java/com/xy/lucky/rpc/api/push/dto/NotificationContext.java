package com.xy.lucky.rpc.api.push.dto;

/**
 * {@link NotificationSendCommand#getContext()} 的约定键：调用方审计上下文，通知中心原样透传给渠道
 * （如 SMS 发送记录落 scene/deviceId/clientIp），<b>不参与模板渲染</b>。
 *
 * <p>全部可选；渠道对缺失键按空处理。调用方可再放自定义键，渠道不认识的键忽略。</p>
 */
public final class NotificationContext {

    /** 业务场景（如 LOGIN / BIND_PHONE），SMS 发送记录 scene 列。 */
    public static final String SCENE = "scene";

    /** 发起请求的设备标识。 */
    public static final String DEVICE_ID = "deviceId";

    /** 发起请求的客户端 IP。 */
    public static final String CLIENT_IP = "clientIp";

    private NotificationContext() {
    }
}
