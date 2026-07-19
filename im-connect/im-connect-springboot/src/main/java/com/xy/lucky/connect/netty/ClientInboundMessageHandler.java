package com.xy.lucky.connect.netty;

import com.xy.lucky.connect.config.LogConstant;
import com.xy.lucky.connect.limiter.UpstreamRateLimiter;
import com.xy.lucky.connect.message.inbound.ClientUpstreamMessageProcessor;
import com.xy.lucky.connect.message.inbound.InboundDispatcherProperties;
import com.xy.lucky.connect.message.inbound.InboundMessageDispatcher;
import com.xy.lucky.connect.mq.RabbitMQService;
import com.xy.lucky.connect.netty.service.HeartbeatTimeoutWheel;
import com.xy.lucky.connect.utils.MessageUtils;
import com.xy.lucky.core.constants.IMConstant;
import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.core.model.IMessageWrap;
import com.xy.lucky.core.utils.StringUtils;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.util.AttributeKey;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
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

    private final ClientUpstreamMessageProcessor upstreamProcessor;
    private final InboundMessageDispatcher inboundMessageDispatcher;
    private final UpstreamRateLimiter upstreamRateLimiter;

    @Value("${brokerId:}")
    private String brokerId;

    @Autowired
    public ClientInboundMessageHandler(ClientUpstreamMessageProcessor upstreamProcessor,
                                       InboundMessageDispatcher inboundMessageDispatcher,
                                       UpstreamRateLimiter upstreamRateLimiter) {
        this.upstreamProcessor = upstreamProcessor;
        this.inboundMessageDispatcher = inboundMessageDispatcher;
        this.upstreamRateLimiter = upstreamRateLimiter;
    }

    ClientInboundMessageHandler(HeartbeatTimeoutWheel ignored,
                                ClientUpstreamMessageProcessor upstreamProcessor,
                                InboundMessageDispatcher inboundMessageDispatcher) {
        this(ignored, upstreamProcessor, inboundMessageDispatcher, UpstreamRateLimiter.disabled());
    }

    ClientInboundMessageHandler(HeartbeatTimeoutWheel ignored,
                                ClientUpstreamMessageProcessor upstreamProcessor,
                                InboundMessageDispatcher inboundMessageDispatcher,
                                UpstreamRateLimiter upstreamRateLimiter) {
        this(upstreamProcessor, inboundMessageDispatcher, upstreamRateLimiter);
    }

    ClientInboundMessageHandler(RabbitMQService rabbitMQService, HeartbeatTimeoutWheel heartbeatTimeoutWheel) {
        this.upstreamProcessor = new ClientUpstreamMessageProcessor(rabbitMQService);
        InboundDispatcherProperties properties = new InboundDispatcherProperties();
        properties.setEnabled(false);
        this.inboundMessageDispatcher = new InboundMessageDispatcher(properties, upstreamProcessor);
        this.upstreamRateLimiter = UpstreamRateLimiter.disabled();
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, IMessageWrap<Object> message) {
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

        // 每连接消息级频控：超频丢弃并回执 SEND_FAILED，但不断连（偶发突发不该断连）。
        // 置于 dispatch 前，避免超频帧挤占会话亲和分片的有界队列而误伤同分片其他用户。
        if (!upstreamRateLimiter.tryAcquire(ctx.channel())) {
            upstreamProcessor.reject(ctx, message, messageType, "发送过于频繁，请稍后重试");
            return;
        }

        boolean accepted = inboundMessageDispatcher.dispatch(ctx, message, userId, messageType);
        if (!accepted) {
            upstreamProcessor.reject(ctx, message, messageType, "服务器繁忙，请稍后重试");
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
