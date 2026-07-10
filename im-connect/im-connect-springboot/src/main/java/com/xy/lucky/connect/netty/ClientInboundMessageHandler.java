package com.xy.lucky.connect.netty;

import com.xy.lucky.connect.config.LogConstant;
import com.xy.lucky.connect.mq.RabbitMQService;
import com.xy.lucky.connect.netty.service.HeartbeatTimeoutWheel;
import com.xy.lucky.connect.utils.JacksonUtil;
import com.xy.lucky.connect.utils.MessageUtils;
import com.xy.lucky.core.constants.IMConstant;
import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.core.model.IMessageWrap;
import com.xy.lucky.core.shard.ConversationKeyResolver;
import com.xy.lucky.core.shard.SessionPartitionResolver;
import com.xy.lucky.core.utils.StringUtils;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.util.AttributeKey;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.InetSocketAddress;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 客户端上行业务消息处理器。
 */
@Slf4j(topic = LogConstant.Message)
@Component
@ChannelHandler.Sharable
@RequiredArgsConstructor
public class ClientInboundMessageHandler extends SimpleChannelInboundHandler<IMessageWrap<Object>> {

    private static final AttributeKey<String> USER_ID_ATTR = AttributeKey.valueOf(IMConstant.IM_USER);
    private static final AttributeKey<String> DEVICE_TYPE_ATTR = AttributeKey.valueOf(IMConstant.IM_DEVICE_TYPE);
    private static final AttributeKey<String> CLIENT_IP_ATTR = AttributeKey.valueOf(IMConstant.IM_CLIENT_IP);

    private static final EnumSet<IMessageType> UPSTREAM_TYPES = EnumSet.of(
            IMessageType.SINGLE_MESSAGE,
            IMessageType.GROUP_MESSAGE,
            IMessageType.VIDEO_MESSAGE,
            IMessageType.GROUP_OPERATION,
            IMessageType.MESSAGE_OPERATION,
            IMessageType.ACK
    );

    private final RabbitMQService rabbitMQService;
    private final HeartbeatTimeoutWheel heartbeatTimeoutWheel;

    @Value("${brokerId:}")
    private String brokerId;

    @Value("${lucky.im.connect.netty.client-upstream-routing-key:${lucky.im.connect.netty.config.clientUpstreamRoutingKey:}}")
    private String clientUpstreamRoutingKey;

    @Value("${lucky.im.connect.rabbitmq.routing-key-prefix:IM-}")
    private String routingKeyPrefix;

    /** 上行分区开关（默认关=老单队列行为，零风险）；打开后按会话键路由到 IM-MESSAGE.{p}。 */
    @Value("${lucky.im.message.upstream.partition-enabled:false}")
    private boolean upstreamPartitionEnabled;

    /** 上行分区数：必须与 im-message 侧一致，否则分区消息落到未绑定路由键被丢弃。 */
    @Value("${lucky.im.message.upstream.partition-count:64}")
    private int upstreamPartitionCount;

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, IMessageWrap<Object> message) {
        heartbeatTimeoutWheel.renew(ctx.channel());

        if (message == null || message.getCode() == null) {
            log.warn("收到空消息或非法 code，忽略上行");
            return;
        }

        IMessageType messageType = IMessageType.getByCode(message.getCode());
        if (messageType == null || !UPSTREAM_TYPES.contains(messageType)) {
            ctx.fireChannelRead(message);
            return;
        }

        String userId = ctx.channel().attr(USER_ID_ATTR).get();
        if (!StringUtils.hasText(userId)) {
            MessageUtils.sendError(ctx, IMessageType.NOT_LOGIN.getCode(), "未登录或登录已失效");
            ctx.close();
            return;
        }

        enrichMessage(ctx, message, userId);

        // 跨服务 MQ 载荷用纯 JSON（避免 EVERYTHING 类型化导致 im-message 反序列化失败）
        String payload = JacksonUtil.toPlainJSONString(message);
        if (!StringUtils.hasText(payload)) {
            log.warn("客户端上行消息序列化为空: type={}, userId={}", messageType, userId);
            return;
        }

        String routingKey = resolveRoutingKey(message, userId);
        final Channel channel = ctx.channel();
        // 关键可靠性：仅当 Broker 确认接收后才向客户端回执 ACK；否则回执 SEND_FAILED 触发客户端重发。
        // 回调运行在 RabbitMQ 确认线程，writeAndFlush 对 Netty Channel 是线程安全的。
        rabbitMQService.sendToBrokerConfirmed(routingKey, payload, message.getRequestId())
                .whenComplete((confirmed, ex) -> {
                    if (Boolean.TRUE.equals(confirmed)) {
                        sendAck(channel, message, userId, messageType);
                        log.debug("客户端消息已确认投递到 MQ: type={}, userId={}, routingKey={}, requestId={}",
                                messageType, userId, routingKey, message.getRequestId());
                    } else {
                        sendSendFailed(channel, message, messageType);
                        log.warn("客户端消息投递失败(未确认): type={}, userId={}, routingKey={}, requestId={}",
                                messageType, userId, routingKey, message.getRequestId());
                    }
                });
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

    /**
     * 上行投递失败回执：告知客户端该 requestId 未被服务端可靠接收，客户端据此重发。
     */
    private void sendSendFailed(Channel channel, IMessageWrap<Object> origin, IMessageType messageType) {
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
                .message("消息发送失败，请重试")
                .build();
        writeIfActive(channel, failed);
    }

    private void writeIfActive(Channel channel, IMessageWrap<Object> msg) {
        if (channel != null && channel.isActive()) {
            channel.writeAndFlush(msg);
        }
    }

    private void enrichMessage(ChannelHandlerContext ctx, IMessageWrap<Object> message, String userId) {
        if (!StringUtils.hasText(message.getRequestId())) {
            message.setRequestId(UUID.randomUUID().toString());
        }
        if (message.getTimestamp() == null || message.getTimestamp() <= 0L) {
            message.setTimestamp(System.currentTimeMillis());
        }
        if (!StringUtils.hasText(message.getDeviceType())) {
            message.setDeviceType(ctx.channel().attr(DEVICE_TYPE_ATTR).get());
        }
        if (!StringUtils.hasText(message.getClientIp())) {
            message.setClientIp(resolveClientIp(ctx));
        }

        Map<String, String> metadata = message.getMetadata();
        if (metadata == null) {
            metadata = new HashMap<>(4);
            message.setMetadata(metadata);
        }
        metadata.putIfAbsent("fromId", userId);
        if (StringUtils.hasText(brokerId)) {
            metadata.putIfAbsent("brokerId", brokerId);
        }

        message.setToken(null);
    }

    private String resolveRoutingKey(IMessageWrap<Object> message, String userId) {
        String base = StringUtils.hasText(clientUpstreamRoutingKey)
                ? clientUpstreamRoutingKey
                : (StringUtils.hasText(routingKeyPrefix) ? routingKeyPrefix : "IM-") + "MESSAGE";
        if (!upstreamPartitionEnabled) {
            return base;
        }
        return SessionPartitionResolver.partitionedName(base, computeUpstreamPartition(message, userId));
    }

    /** 按会话键计算上行分区：群聊=groupId，单聊=有序双方；无会话(ACK 等)兜底按发送用户。 */
    private int computeUpstreamPartition(IMessageWrap<Object> message, String userId) {
        int n = Math.max(1, upstreamPartitionCount);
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

    private static String asString(Object o) {
        return o == null ? null : String.valueOf(o);
    }

    private String resolveClientIp(ChannelHandlerContext ctx) {
        // 优先使用握手时经可信代理头解析并绑定的真实客户端 IP
        String bound = ctx.channel().attr(CLIENT_IP_ATTR).get();
        if (StringUtils.hasText(bound)) {
            return bound;
        }
        if (ctx.channel().remoteAddress() instanceof InetSocketAddress socketAddress) {
            return socketAddress.getAddress() == null
                    ? socketAddress.getHostString()
                    : socketAddress.getAddress().getHostAddress();
        }
        return null;
    }
}
