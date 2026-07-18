package com.xy.lucky.message.push;

import java.util.List;

/**
 * 离线推送触发器——由 {@code DefaultMessageLifecycleOrchestrator} 在「消息落离线库」的同一时机调用。
 * <p>
 * 之所以挂在编排器而非 im-connect：{@code resolveRoutingPlan} 已完成<b>全局</b>（跨 connect 节点，
 * 查 Redis {@code im:user:{uid}} 注册表）在线判定；单节点判 {@code channels.isEmpty()} 是错的。
 * <p>
 * 实现须<b>异步、不抛异常</b>，绝不阻塞或拖垮消息主链路。总开关 {@code lucky.im.push.enabled=false}
 * 时应整体 no-op。
 */
public interface OfflinePushTrigger {

    /**
     * 一批离线收件人需要系统推送唤起。
     *
     * @param offlineUserIds 离线收件人（已判定整体离线）
     * @param envelopeCode   信封码（MessageType：1000 单聊 / 1001 群聊 …）；降级路径可能为 null
     * @param payload        原始业务消息体（Object 或其 JSON 文本）
     * @param messageId      全局消息 ID
     */
    void onOffline(List<String> offlineUserIds, Integer envelopeCode, Object payload, String messageId);
}
