package com.xy.lucky.connect.message.inbound;

import com.xy.lucky.connect.config.LogConstant;
import com.xy.lucky.connect.mq.MessageBrokerPublisher;
import com.xy.lucky.connect.utils.JacksonUtil;
import com.xy.lucky.connect.utils.MessageUtils;
import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.core.model.IMessageWrap;
import com.xy.lucky.core.shard.ConversationKeyResolver;
import com.xy.lucky.core.shard.SessionPartitionResolver;
import com.xy.lucky.core.utils.StringUtils;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 客户端上行业务消息投递处理器。
 * <p>该类封装 MQ payload、路由键计算、publisher confirm 和客户端回执，
 * 使 Netty handler 与分片调度层保持轻量、可测试。</p>
 */
@Slf4j(topic = LogConstant.Message)
@Component
@RequiredArgsConstructor
public class ClientUpstreamMessageProcessor {

    private final MessageBrokerPublisher messageBrokerPublisher;
    private final AtomicLong droppedReplies = new AtomicLong();

    @Value("${brokerId:}")
    private String brokerId;

    @Value("${lucky.im.connect.netty.client-upstream-routing-key:${lucky.im.connect.netty.config.clientUpstreamRoutingKey:}}")
    private String clientUpstreamRoutingKey;

    @Value("${lucky.im.connect.rabbitmq.routing-key-prefix:IM-}")
    private String routingKeyPrefix;

    @Value("${lucky.im.message.kafka.upstream-topic:im.message.upstream}")
    private String messageKafkaUpstreamTopic;

    @Value("${lucky.im.live.kafka.upstream-topic:im.live.upstream}")
    private String liveKafkaUpstreamTopic;

    /**
     * 呼叫信令（{@code VIDEO_MESSAGE}）的上行路由键：直投 im-live，与消息类分流，不再经 im-message 中转。
     * 必须与 im-live 侧 {@code lucky.im.live.rabbitmq.upstream.routing-key} 一致，否则呼叫落不到 im-live 队列。
     */
    @Value("${lucky.im.live.rabbitmq.upstream.routing-key:IM-LIVE}")
    private String liveUpstreamRoutingKey;

    /**
     * 默认 true，与 im-message 侧 {@code lucky.im.message.partition.affinity-enabled} 的 base 配置对齐。
     * 两侧默认值必须同向：若此处默认 false 而消费端亲和默认开启，上行不进分区队列，
     * 分区队列空转、消息从老单队列被竞争消费，会话内保序会静默失效。
     */
    @Value("${lucky.im.message.upstream.partition-enabled:true}")
    private boolean upstreamPartitionEnabled;

    /** 必须与 im-message 侧 {@code lucky.im.message.upstream.partition-count} 一致，否则消息路由不到队列。 */
    @Value("${lucky.im.message.upstream.partition-count:64}")
    private int upstreamPartitionCount;

    /**
     * 启动回显生效的上行分区配置，便于运维与 im-message 侧对眼（防两侧配置漂移）。
     * partition-count 须两侧一致；partition-enabled(路由) 与 im-message 的 affinity-enabled(独占消费) 须协调。
     */
    @PostConstruct
    void logPartitionConfig() {
        log.info("上行分区配置(connect侧): partition-enabled={}, partition-count={}。"
                        + "须与 im-message 侧 partition-count 一致(否则分区消息落不到队列)；"
                        + "affinity 开启时本侧须 enabled=true，否则会话保序静默降级。",
                upstreamPartitionEnabled, upstreamPartitionCount);
    }

    public void process(ChannelHandlerContext ctx, IMessageWrap<Object> message, String userId, IMessageType messageType) {
        ensureCallRoomId(message, messageType);
        String payload = JacksonUtil.toPlainJSONString(message);
        if (!StringUtils.hasText(payload)) {
            log.warn("客户端上行消息序列化为空: type={}, userId={}", messageType, userId);
            reject(ctx, message, messageType, "消息发送失败，请重试");
            return;
        }

        // 会话保序分片键每消息只算一次：原来 resolveDestination 与 resolveMessageKey 各算一次，重复哈希
        boolean video = messageType == IMessageType.VIDEO_MESSAGE;
        int shard = video ? 0 : resolveShard(message, userId, upstreamPartitionCount);
        String destination = resolveDestination(messageType, video, shard);
        String key = resolveMessageKey(message, userId, messageType, shard);
        Channel channel = ctx.channel();
        messageBrokerPublisher.publishConfirmed(destination, key, payload, message.getRequestId())
                .whenComplete((confirmed, ex) -> {
                    if (ex == null && Boolean.TRUE.equals(confirmed)) {
                        sendAck(channel, message, userId, messageType);
                        log.debug("客户端消息已确认投递到 MQ: transport={}, type={}, userId={}, destination={}, requestId={}",
                                messageBrokerPublisher.transport(), messageType, userId, destination, message.getRequestId());
                    } else {
                        sendSendFailed(channel, message, messageType, "消息发送失败，请重试");
                        log.warn("客户端消息投递失败(未确认): transport={}, type={}, userId={}, destination={}, requestId={}, err={}",
                                messageBrokerPublisher.transport(), messageType, userId, destination, message.getRequestId(), ex == null ? "" : ex.toString());
                    }
                });
    }

    public void reject(ChannelHandlerContext ctx, IMessageWrap<Object> message, IMessageType messageType, String reason) {
        sendSendFailed(ctx.channel(), message, messageType, reason);
    }

    public int resolveShard(IMessageWrap<Object> message, String userId, int shardCount) {
        int n = Math.max(1, shardCount);
        Object data = message == null ? null : message.getData();
        if (data instanceof Map<?, ?> m) {
            String groupId = asString(m.get("groupId"));
            if (StringUtils.hasText(groupId)) {
                return ConversationKeyResolver.groupPartition(groupId, n);
            }
            String fromId = asString(m.get("fromId"));
            String toId = asString(m.get("toId"));
            if (StringUtils.hasText(fromId) && StringUtils.hasText(toId)) {
                return ConversationKeyResolver.singlePartition(fromId, toId, n);
            }
        }
        return SessionPartitionResolver.partitionOf(userId, n);
    }

    private void sendAck(Channel channel, IMessageWrap<Object> origin, String userId, IMessageType messageType) {
        Map<String, Object> ackData = new HashMap<>(4);
        ackData.put("status", "accepted");
        ackData.put("originCode", origin.getCode());
        ackData.put("originType", messageType.name());
        ackData.put("requestId", origin.getRequestId());

        IMessageWrap<Object> ack = IMessageWrap.builder()
                .code(IMessageType.ACK_RESP.getCode())
                .requestId(origin.getRequestId())
                .timestamp(System.currentTimeMillis())
                .deviceType(origin.getDeviceType())
                .data(ackData)
                .message("消息已接收")
                .build();

        Map<String, String> metadata = new HashMap<>(4);
        metadata.put("fromId", "server");
        metadata.put("toId", userId);
        if (StringUtils.hasText(brokerId)) {
            metadata.put("brokerId", brokerId);
        }
        ack.setMetadata(metadata);
        writeIfActive(channel, ack);
    }

    private void sendSendFailed(Channel channel, IMessageWrap<Object> origin, IMessageType messageType, String reason) {
        Map<String, Object> data = new HashMap<>(4);
        data.put("status", "failed");
        data.put("originCode", origin.getCode());
        data.put("originType", messageType.name());
        data.put("requestId", origin.getRequestId());

        IMessageWrap<Object> failed = IMessageWrap.builder()
                .code(IMessageType.SEND_FAILED.getCode())
                .requestId(origin.getRequestId())
                .timestamp(System.currentTimeMillis())
                .deviceType(origin.getDeviceType())
                .data(data)
                .message(reason)
                .build();
        writeIfActive(channel, failed);
    }

    /**
     * 背压门控的回执写出（ACK/SEND_FAILED）：与下行扇出同一口径——通道不可写（出站缓冲已到高水位）时丢弃回执
     * 而不再往缓冲里堆，避免慢消费者把本节点堆内存拖垮；客户端按应用层 ack 超时重发/HTTP 兜底。
     */
    private void writeIfActive(Channel channel, IMessageWrap<Object> msg) {
        if (MessageUtils.pushIfWritable(channel, msg)) {
            return;
        }
        if (channel != null && channel.isActive()) {
            long total = droppedReplies.incrementAndGet();
            log.debug("客户端回执因通道不可写丢弃: event=connect.upstream action=reply status=dropped reason=channel_not_writable code={} requestId={} channelId={} dropped={}",
                    msg.getCode(), msg.getRequestId(), channel.id().asShortText(), total);
        }
    }

    /** 因通道不可写而丢弃的回执数（监控/诊断）。 */
    public long getDroppedReplies() {
        return droppedReplies.get();
    }

    private String resolveDestination(IMessageType messageType, boolean video, int shard) {
        if ("kafka".equalsIgnoreCase(messageBrokerPublisher.transport())) {
            return video ? liveKafkaUpstreamTopic : messageKafkaUpstreamTopic;
        }
        // 呼叫信令直投 im-live：与消息类分流，不分区——权威状态机按 roomId 串行裁决，无需会话保序分区。
        if (video) {
            return liveUpstreamRoutingKey;
        }
        String base = StringUtils.hasText(clientUpstreamRoutingKey)
                ? clientUpstreamRoutingKey
                : (StringUtils.hasText(routingKeyPrefix) ? routingKeyPrefix : "IM-") + "MESSAGE";
        if (!upstreamPartitionEnabled) {
            return base;
        }
        return SessionPartitionResolver.partitionedName(base, shard);
    }

    /**
     * 呼叫发起帧(700/701)缺 roomId 时在 connect 侧补齐(与客户端 newP2PRoomId 同口径:
     * call-p2p-&lt;media&gt;-&lt;uuid&gt;,前缀须与 im-live Constants.P2P_ROOM_PREFIX 一致)。
     *
     * <p><b>多实例正确性的关键</b>:im-live 按 Kafka key=roomId 分区亲和(同 roomId 固定落同一实例
     * 的状态机)。若把 roomId 生成留给 im-live 兜底,「生成 roomId 的实例」由 fallback key 随机决定,
     * 与后续按 roomId 分区选中的实例大概率不同——同一通话裂到两个状态机。在发布<b>之前</b>补齐,
     * 首帧与后续帧就用同一个 key,主叫从 INVITING 帧回读该 roomId,链路自洽。
     */
    @SuppressWarnings("unchecked")
    private void ensureCallRoomId(IMessageWrap<Object> message, IMessageType messageType) {
        if (messageType != IMessageType.VIDEO_MESSAGE) {
            return;
        }
        Object data = message == null ? null : message.getData();
        if (!(data instanceof Map<?, ?> m)) {
            return;
        }
        Object type = m.get("type");
        String typeStr = type == null ? null : String.valueOf(type);
        boolean isStart = "700".equals(typeStr) || "701".equals(typeStr);
        if (!isStart || StringUtils.hasText(asString(m.get("roomId")))) {
            return;
        }
        String media = "700".equals(typeStr) ? "voice" : "video";
        ((Map<String, Object>) m).put("roomId", "call-p2p-" + media + "-" + java.util.UUID.randomUUID());
    }

    private String resolveMessageKey(IMessageWrap<Object> message, String userId, IMessageType messageType, int shard) {
        if (messageType == IMessageType.VIDEO_MESSAGE) {
            Object data = message == null ? null : message.getData();
            if (data instanceof Map<?, ?> m) {
                String roomId = asString(m.get("roomId"));
                if (StringUtils.hasText(roomId)) {
                    return roomId;
                }
            }
            // 视频帧缺 roomId 的罕见兜底：此时未预算 shard，就地补算（非热路径）
            return String.valueOf(resolveShard(message, userId, upstreamPartitionCount));
        }
        return String.valueOf(shard);
    }

    private static String asString(Object o) {
        return o == null ? null : String.valueOf(o);
    }
}
