package com.xy.lucky.rpc.api.message;

/**
 * 通知投递能力（Dubbo RPC）——由<b>消息模块</b>统一实现。
 *
 * <p>通知的「发送能力」内聚在消息模块（复用其实时推送/在线路由等基础设施）；业务模块只负责
 * 「发什么、发给谁」的编排，经此 RPC 调用，实现职责清晰、能力复用。
 */
public interface NotificationDubboService {

    /**
     * 下发一条通知给一个或多个收件人（按类别路由信令码，逐人推送）。
     */
    void notify(NotificationRequest request);
}
