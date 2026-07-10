package com.xy.lucky.message.message;

import java.util.Collection;

/**
 * 消息生命周期编排接口，负责统一组织消息从分发到状态更新的全链路流程。
 */
public interface MessageLifecycleOrchestrator {

    /**
     * 分发消息到目标用户，在线用户实时推送，离线用户写入离线队列。
     *
     * @param messageType   消息类型编码
     * @param payload       原始业务消息体
     * @param targetUserIds 目标用户集合
     * @param messageId     全局消息 ID
     * @param sessionId     会话 ID（分片键；控制类消息如视频信令可为 null，此时按 messageId 兜底分片）
     */
    void dispatch(Integer messageType, Object payload, Collection<String> targetUserIds, String messageId, String sessionId);

    /**
     * 向单个用户实时推送一条控制类消息（不落库、不做投递状态追踪、不写离线）。
     * <p>
     * 适用于上行处理失败等即时反馈：用户在线才推送，离线则忽略（无需重放）。
     *
     * @param code   消息类型编码
     * @param data   业务数据（客户端可见）
     * @param userId 目标用户 ID
     */
    void pushRealtimeToUser(Integer code, Object data, String userId);

    /**
     * 投递一条通知给单个收件人：在线直推；离线且 {@code persist} 为真时落离线库，重连后补投。
     *
     * @param code        信令码（由通知类别决定）
     * @param event       通知事件（客户端可见）
     * @param recipientId 收件人 ID
     * @param persist     离线是否持久化补投
     */
    void deliverNotification(Integer code, Object event, String recipientId, boolean persist);

    /**
     * 同步客户端确认状态。
     *
     * @param messageId 消息 ID
     * @param userId    用户 ID
     */
    void acknowledge(String messageId, String userId);

    /**
     * 将用户离线消息重放到实时通道。
     *
     * @param userId 用户 ID
     */
    void replayOfflineMessages(String userId);
}
