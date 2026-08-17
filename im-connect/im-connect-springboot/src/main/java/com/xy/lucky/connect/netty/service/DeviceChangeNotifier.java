package com.xy.lucky.connect.netty.service;

import com.xy.lucky.connect.mq.MessageBrokerPublisher;
import com.xy.lucky.connect.redis.RouteValueCodec;
import com.xy.lucky.connect.redis.UserRouteStore;
import com.xy.lucky.connect.utils.JacksonUtil;
import com.xy.lucky.core.constants.IMConstant;
import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.core.model.IMRouteValue;
import com.xy.lucky.core.model.IMessageWrap;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.*;

/**
 * 「本人在线设备变化」实时通知：某端登录接入 / 断开后，告知<b>本人其余在线端</b>重拉设备列表。
 *
 * <p><b>为什么由连接层发</b>：只有 im-connect 知道谁连上/断开了，im-business 无从感知；
 * 而连接层手上正好有注册表（谁在哪个 broker）和 MQ 发布能力，绕道业务服务只会给登录热路径
 * 平添一次同步 RPC。
 *
 * <p><b>为什么不持久化</b>：这是纯刷新触发器。离线期间攒下的「某端上线了」重放出来毫无意义，
 * 只会让设备列表抖动——故直接发 903，不经 outbox / 离线存储。
 *
 * <p>投递到该用户<b>所有</b> broker（含本节点）：多端可能分连不同节点，
 * {@code BusinessNotificationProcess} 在每个节点只推本地通道，不会重复投递。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DeviceChangeNotifier {

    private final UserRouteStore userRouteStore;
    private final MessageBrokerPublisher messageBrokerPublisher;

    @Value("${lucky.im.connect.kafka.downlink-topic-prefix:im.connect.downlink.}")
    private String connectDownlinkTopicPrefix;

    /**
     * 设备变更广播总开关。注册/登出时的 Redis 查 broker + Kafka 发布在百万级连接下
     * 是建连风暴期的 CPU/IO 大户；纯连接容量压测/纯在线 IM 场景可关闭。
     */
    @Value("${lucky.im.connect.device-change-notify-enabled:true}")
    private boolean deviceChangeNotifyEnabled;

    /**
     * 广播「设备列表变了」。
     *
     * <p>失败只记日志、绝不外抛：它是<b>锦上添花</b>的实时刷新——登录/断线清理是主流程，
     * 不能因为一条通知发不出去就让用户登不上或连接清理中断。丢了这条，用户手动刷新即可恢复。
     *
     * @param userId 发生变化的用户
     * @param reason 变化原因（login / logout），仅用于日志与客户端调试，不参与路由
     */
    public void notifyDeviceChanged(String userId, String reason) {
        if (!deviceChangeNotifyEnabled) {
            return;
        }
        if (!StringUtils.hasText(userId)) {
            return;
        }
        try {
            Set<String> brokers = loadBrokers(userId);
            if (brokers.isEmpty()) {
                // 最后一端刚断开：已无人可通知，正常情况
                log.debug("设备变更通知跳过: event=connect.device action=notify-change status=skipped userId={} reason={} detail=no_online_broker",
                        userId, reason);
                return;
            }
            // 必须是 toPlainJSONString（纯 JSON）：消费端 MessageHandler 用 parsePlainObject 解析。
            // 用类型化的 toJSONString 会带上 default typing 的 WRAPPER_ARRAY，消费端直接解析失败 →
            // 通知被静默丢弃（发送方毫无感知）。与 im-message 发 MQ 的口径一致。
            String payload = JacksonUtil.toPlainJSONString(new IMessageWrap<>()
                    .setCode(IMessageType.BUSINESS_NOTIFICATION.getCode())
                    .setIds(List.of(userId))
                    .setData(buildEvent(userId, reason)));
            for (String broker : brokers) {
                messageBrokerPublisher.publish(resolveDownlinkDestination(broker), userId, payload);
            }
            log.debug("设备变更通知投递完成: event=connect.device action=notify-change status=success userId={} reason={} brokerCount={}",
                    userId, reason, brokers.size());
        } catch (Exception e) {
            log.warn("设备变更通知投递失败: event=connect.device action=notify-change status=degraded userId={} reason={} error={}",
                    userId, reason, e.getMessage(), e);
        }
    }

    private String resolveDownlinkDestination(String brokerId) {
        return "kafka".equalsIgnoreCase(messageBrokerPublisher.transport())
                ? connectDownlinkTopicPrefix + brokerId
                : brokerId;
    }

    /**
     * 事件体与 im-business 经 NotificationDubboService 下发的 BusinessNotificationEvent 同形，
     * 客户端一套解析逻辑通吃。此处不引 im-message-rpc-api（连接层不该依赖业务 RPC 契约），
     * 故用同名字段的 Map——字段名变更时两侧都要动，靠 DeviceChangeNotifierTest 钉住。
     */
    private Map<String, Object> buildEvent(String userId, String reason) {
        Map<String, Object> event = new HashMap<>();
        event.put("eventId", UUID.randomUUID().toString());
        event.put("version", 1);
        event.put("eventType", IMConstant.EVENT_DEVICE_ONLINE_CHANGED);
        event.put("entityType", "device");
        event.put("entityId", userId);
        event.put("actorId", userId);
        event.put("recipientId", userId);
        event.put("targetId", userId);
        event.put("occurredAt", System.currentTimeMillis());
        event.put("attributes", Map.of("reason", reason == null ? "" : reason));
        return event;
    }

    /**
     * 取该用户当前所有在线 broker。
     *
     * <p>必须用 {@link IMRouteValue#allBrokerIds()} 而非用户级 {@code brokerId}：
     * 后者是单值、会被后登录端覆盖，多端分连不同节点时只能通知到最后登录的那个。
     * 读取经 {@link UserRouteStore#readRoute}，灰度期按 read-mode 走 Hash 桶 / 旧 String 键 / 回退。
     */
    private Set<String> loadBrokers(String userId) {
        // 经 RouteValueCodec：旧线格式（IMRegisterUser）回退解析，不至于把灰度期存量在线用户当成无 broker
        return RouteValueCodec.decode(userRouteStore.readRoute(userId))
                .map(IMRouteValue::allBrokerIds)
                .orElseGet(Set::of);
    }
}
