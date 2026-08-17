package com.xy.lucky.connect.netty;

import com.google.protobuf.InvalidProtocolBufferException;
import com.xy.lucky.connect.config.LogConstant;
import com.xy.lucky.connect.config.properties.NettyProperties;
import com.xy.lucky.connect.domain.proto.IMessageProto;
import com.xy.lucky.connect.netty.service.ConnectionHeartbeatState;
import com.xy.lucky.connect.netty.service.HeartbeatTimeoutWheel;
import com.xy.lucky.connect.netty.service.RouteHeartbeatKeys;
import com.xy.lucky.core.constants.IMConstant;
import com.xy.lucky.core.constants.RouteKeys;
import com.xy.lucky.core.model.IMessageWrap;
import com.xy.lucky.core.utils.JwtUtil;
import com.xy.lucky.core.utils.StringUtils;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.*;
import io.netty.handler.codec.http.FullHttpRequest;
import io.netty.handler.codec.http.HttpHeaderNames;
import io.netty.handler.codec.http.QueryStringDecoder;
import io.netty.handler.codec.http.cookie.Cookie;
import io.netty.handler.codec.http.cookie.ServerCookieDecoder;
import io.netty.util.AttributeKey;
import io.netty.util.ReferenceCountUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.NoSuchElementException;

/**
 * 高性能鉴权处理器
 * <p>
 * - 支持 WebSocket 握手鉴权 & TCP 长连接鉴权
 * - 零拷贝解析：避免不必要的 byte[] 分配
 * - 协议自适应：根据配置优先尝试对应协议解析
 * - 快速失败：鉴权失败立即关闭连接，减少资源占用
 * - 单次认证：认证通过后从 Pipeline 移除，不再参与后续消息处理
 */
@Slf4j(topic = LogConstant.Auth)
@Component
@ChannelHandler.Sharable
public class AuthHandler extends ChannelInboundHandlerAdapter {

    public static final AttributeKey<String> USER_ID_ATTR = AttributeKey.valueOf(IMConstant.IM_USER);
    public static final AttributeKey<String> DEVICE_TYPE_ATTR = AttributeKey.valueOf(IMConstant.IM_DEVICE_TYPE);
    public static final AttributeKey<String> CLIENT_IP_ATTR = AttributeKey.valueOf(IMConstant.IM_CLIENT_IP);
    public static final AttributeKey<ConnectionHeartbeatState> HEARTBEAT_STATE_ATTR =
            AttributeKey.valueOf("im_heartbeat_state");

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String BEARER_PREFIX = "bearer ";

    private final HeartbeatLoginHandler heartbeatLoginHandler;
    private final ClientInboundMessageHandler clientInboundMessageHandler;
    private final HeartbeatTimeoutWheel heartbeatTimeoutWheel;
    private final NettyProperties nettyProperties;

    /**
     * 是否信任前置代理/网关注入的 X-Forwarded-For / X-Real-IP。
     * 生产中 connect 仅经网关/LB 暴露时应为 true；若直连暴露则应置 false 以防伪造。
     */
    private final boolean trustProxyHeaders;

    public AuthHandler(HeartbeatLoginHandler heartbeatLoginHandler,
                       ClientInboundMessageHandler clientInboundMessageHandler,
                       HeartbeatTimeoutWheel heartbeatTimeoutWheel,
                       NettyProperties nettyProperties,
                       @Value("${lucky.im.connect.netty.trust-proxy-headers:true}") boolean trustProxyHeaders) {
        this.heartbeatLoginHandler = heartbeatLoginHandler;
        this.clientInboundMessageHandler = clientInboundMessageHandler;
        this.heartbeatTimeoutWheel = heartbeatTimeoutWheel;
        this.nettyProperties = nettyProperties;
        this.trustProxyHeaders = trustProxyHeaders;
    }

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) {
        try {
            if (msg instanceof FullHttpRequest request) {
                handleHttpHandshake(ctx, request);
            } else if (msg instanceof ByteBuf buf) {
                handleByteBuf(ctx, buf);
            } else if (msg instanceof String text) {
                handleString(ctx, text);
            } else if (msg instanceof IMessageWrap<?> pojo) {
                handlePojo(ctx, pojo);
            } else {
                // 未知消息类型，传递给下一个 Handler
                ctx.fireChannelRead(msg);
            }
        } catch (Exception ex) {
            log.error("鉴权处理异常: event=connect.auth action=authenticate status=failed channelId={} reason={}",
                    ctx.channel().id().asShortText(), ex.getMessage(), ex);
            ReferenceCountUtil.release(msg);
            closeOnFailure(ctx);
        }
    }

    /**
     * 处理 HTTP 握手请求 (WebSocket 升级)
     */
    private void handleHttpHandshake(ChannelHandlerContext ctx, FullHttpRequest request) {
        AuthResult result = extractFromHttpRequest(request);

        if (!result.isValid()) {
            log.warn("HTTP 握手鉴权失败: event=connect.auth action=http-handshake status=failed channelId={} path={} reason=invalid_token",
                    ctx.channel().id().asShortText(), requestPath(request.uri()));
            sendUnauthorizedAndClose(ctx);
            ReferenceCountUtil.release(request);
            return;
        }

        log.debug("HTTP 握手鉴权成功: event=connect.auth action=http-handshake status=success channelId={} path={} userId={} deviceType={}",
                ctx.channel().id().asShortText(), requestPath(request.uri()), result.userId, result.deviceType);

        // 解析并绑定客户端真实 IP（经可信网关/LB 的 XFF），供后续风控/审计使用
        bindClientIp(ctx, request);

        // 重写 URI 为标准 WebSocket 路径
        request.setUri(nettyProperties.getWebsocket().getPath());

        // 绑定用户信息到 Channel
        bindUserAttributes(ctx, result);

        // 注入后续处理器并移除自身
        ensurePostAuthPipeline(ctx);

        ctx.fireChannelRead(request);
    }

    /**
     * 处理 TCP ByteBuf 消息
     */
    private void handleByteBuf(ChannelHandlerContext ctx, ByteBuf buf) {
        // 标记读索引，便于后续传递完整数据
        buf.markReaderIndex();

        AuthResult result = extractFromByteBuf(buf);

        // 重置读索引，确保下游 Handler 能读取完整数据
        buf.resetReaderIndex();

        if (!result.isValid()) {
            log.warn("TCP ByteBuf 鉴权失败: event=connect.auth action=tcp-bytebuf status=failed channelId={} reason=invalid_token",
                    ctx.channel().id().asShortText());
            // 本 handler 是该帧的终点（不再 fireChannelRead），必须自己释放引用计数，否则每次鉴权失败泄漏一个 ByteBuf
            ReferenceCountUtil.release(buf);
            closeOnFailure(ctx);
            return;
        }

        log.debug("TCP ByteBuf 鉴权成功: event=connect.auth action=tcp-bytebuf status=success channelId={} userId={} deviceType={}",
                ctx.channel().id().asShortText(), result.userId, result.deviceType);

        bindUserAttributes(ctx, result);
        ensurePostAuthPipeline(ctx);
        ctx.fireChannelRead(buf);
    }

    /**
     * 处理 TCP 文本消息
     */
    private void handleString(ChannelHandlerContext ctx, String text) {
        AuthResult result = extractFromString(text);

        if (!result.isValid()) {
            log.warn("TCP String 鉴权失败: event=connect.auth action=tcp-string status=failed channelId={} reason=invalid_token",
                    ctx.channel().id().asShortText());
            closeOnFailure(ctx);
            return;
        }

        log.debug("TCP String 鉴权成功: event=connect.auth action=tcp-string status=success channelId={} userId={} deviceType={}",
                ctx.channel().id().asShortText(), result.userId, result.deviceType);

        bindUserAttributes(ctx, result);
        ensurePostAuthPipeline(ctx);
        ctx.fireChannelRead(text);
    }

    /**
     * 处理已解码的 POJO 消息
     */
    private void handlePojo(ChannelHandlerContext ctx, IMessageWrap<?> pojo) {
        String userId = validateToken(pojo.getToken());

        if (userId == null) {
            log.warn("TCP POJO 鉴权失败: event=connect.auth action=tcp-pojo status=failed channelId={} reason=invalid_token",
                    ctx.channel().id().asShortText());
            closeOnFailure(ctx);
            return;
        }

        log.debug("TCP POJO 鉴权成功: event=connect.auth action=tcp-pojo status=success channelId={} userId={} deviceType={}",
                ctx.channel().id().asShortText(), userId, pojo.getDeviceType());

        bindUserAttributes(ctx, new AuthResult(userId, pojo.getDeviceType(), pojo.getToken()));
        ensurePostAuthPipeline(ctx);
        ctx.fireChannelRead(pojo);
    }

    // ==================== 核心提取逻辑 ====================

    /**
     * 从 HTTP 请求中提取认证信息
     */
    private AuthResult extractFromHttpRequest(FullHttpRequest req) {
        String token = extractTokenFromHttp(req);
        String userId = validateToken(token);
        String deviceType = extractDeviceTypeFromHttp(req);
        return new AuthResult(userId, deviceType, token);
    }

    /**
     * 从 ByteBuf 中提取认证信息（零拷贝优化）
     */
    private AuthResult extractFromByteBuf(ByteBuf buf) {
        int readableBytes = buf.readableBytes();
        if (readableBytes == 0) {
            return AuthResult.INVALID;
        }

        byte[] bytes;
        if (buf.hasArray()) {
            bytes = new byte[readableBytes];
            System.arraycopy(buf.array(), buf.arrayOffset() + buf.readerIndex(), bytes, 0, readableBytes);
        } else {
            bytes = new byte[readableBytes];
            buf.getBytes(buf.readerIndex(), bytes);
        }

        boolean protoFirst = "proto".equalsIgnoreCase(nettyProperties.getProtocol());
        AuthFields fields = protoFirst ? extractProtoFields(bytes) : extractJsonFields(bytes);
        if (!StringUtils.hasText(fields.token)) {
            fields = protoFirst ? extractJsonFields(bytes) : extractProtoFields(bytes);
        }
        return authenticate(fields);
    }

    /**
     * 从文本中提取认证信息
     */
    private AuthResult extractFromString(String text) {
        if (StringUtils.isBlank(text)) {
            return AuthResult.INVALID;
        }

        String trimmed = text.trim();
        String token = null;
        String deviceType = null;

        // 尝试 JSON 解析
        if (trimmed.startsWith("{")) {
            try {
                JsonNode node = MAPPER.readTree(trimmed);
                token = getTextValue(node, "token");
                deviceType = getTextValue(node, "deviceType");
                JsonNode data = node.get("data");
                if (token == null && data != null) {
                    token = getTextValue(data, "token");
                }
                if (deviceType == null && data != null) {
                    deviceType = getTextValue(data, "deviceType");
                }
            } catch (Exception ignored) {
            }
        }

        // 尝试 URL 参数格式 (token=xxx&deviceType=xxx)
        if (token == null) {
            token = extractUrlParam(trimmed, "token");
            deviceType = extractUrlParam(trimmed, "deviceType");
        }

        String userId = validateToken(token);
        return new AuthResult(userId, deviceType, token);
    }

    // ==================== HTTP 提取方法 ====================

    private String extractTokenFromHttp(FullHttpRequest req) {
        // 1. URL 参数
        QueryStringDecoder decoder = new QueryStringDecoder(req.uri());
        List<String> tokens = decoder.parameters().get("token");
        if (tokens != null && !tokens.isEmpty()) {
            return tokens.get(0);
        }

        // 2. Authorization Header
        String auth = req.headers().get(HttpHeaderNames.AUTHORIZATION);
        if (StringUtils.hasText(auth)) {
            String trimmed = auth.trim();
            if (trimmed.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
                return trimmed.substring(7).trim();
            }
            return trimmed;
        }

        // 3. Cookie
        String cookieHeader = req.headers().get(HttpHeaderNames.COOKIE);
        return extractTokenFromCookieHeader(cookieHeader);
    }

    private String extractDeviceTypeFromHttp(FullHttpRequest req) {
        // URL 参数优先
        QueryStringDecoder decoder = new QueryStringDecoder(req.uri());
        List<String> types = decoder.parameters().get("deviceType");
        if (types != null && !types.isEmpty()) {
            return types.get(0);
        }

        // Header 备选
        return req.headers().get("X-Device-Type");
    }

    // ==================== Proto/JSON 解析方法 ====================

    private AuthFields extractProtoFields(byte[] bytes) {
        try {
            IMessageProto.IMessageWrap proto = IMessageProto.IMessageWrap.parseFrom(bytes);
            return new AuthFields(proto.getToken(), proto.getDeviceType());
        } catch (InvalidProtocolBufferException e) {
            return AuthFields.EMPTY;
        }
    }

    private AuthFields extractJsonFields(byte[] bytes) {
        try {
            String text = new String(bytes, StandardCharsets.UTF_8).trim();
            if (text.isEmpty() || !text.startsWith("{")) return AuthFields.EMPTY;

            JsonNode node = MAPPER.readTree(text);
            String token = getTextValue(node, "token");
            String deviceType = getTextValue(node, "deviceType");
            JsonNode data = node.get("data");
            if (data != null) {
                if (!StringUtils.hasText(token)) token = getTextValue(data, "token");
                if (!StringUtils.hasText(deviceType)) deviceType = getTextValue(data, "deviceType");
            }
            return new AuthFields(token, deviceType);
        } catch (Exception e) {
            return AuthFields.EMPTY;
        }
    }

    // ==================== 工具方法 ====================

    private String validateToken(String token) {
        if (StringUtils.isBlank(token) || !JwtUtil.validateAccessToken(token)) {
            return null;
        }
        String userId = JwtUtil.getUsername(token);
        return StringUtils.hasText(userId) ? userId : null;
    }

    private AuthResult authenticate(AuthFields fields) {
        return new AuthResult(validateToken(fields.token), fields.deviceType, fields.token);
    }

    static String extractTokenFromCookieHeader(String cookieHeader) {
        if (!StringUtils.hasText(cookieHeader)) {
            return null;
        }
        for (Cookie cookie : ServerCookieDecoder.LAX.decodeAll(cookieHeader)) {
            if ("token".equalsIgnoreCase(cookie.name())) {
                return cookie.value();
            }
        }
        return null;
    }

    private String getTextValue(JsonNode node, String field) {
        JsonNode fieldNode = node.get(field);
        return (fieldNode != null && fieldNode.isTextual()) ? fieldNode.asText() : null;
    }

    private String extractUrlParam(String text, String paramName) {
        String search = paramName + "=";
        int idx = text.indexOf(search);
        if (idx < 0) return null;

        String sub = text.substring(idx + search.length());
        int ampIdx = sub.indexOf('&');
        return (ampIdx >= 0 ? sub.substring(0, ampIdx) : sub).trim();
    }

    private void bindUserAttributes(ChannelHandlerContext ctx, AuthResult result) {
        ctx.channel().attr(USER_ID_ATTR).set(result.userId);
        ctx.channel().attr(DEVICE_TYPE_ATTR).set(result.deviceType);
        // 心跳复用预编码 key，避免百万连接每轮心跳产生百万个临时 String/byte[]。
        // 灰度期同时预编码旧 String 键与新 Hash 桶键+field，续期时按 write-mode 二选一/双写。
        long expiresAtMillis = 0L;
        if (StringUtils.hasText(result.token)) {
            try {
                java.util.Date expiresAt = JwtUtil.getExpiresAt(result.token);
                expiresAtMillis = expiresAt == null ? 0L : expiresAt.getTime();
            } catch (Exception ignored) {
            }
        }
        ctx.channel().attr(HEARTBEAT_STATE_ATTR).set(new ConnectionHeartbeatState(
                new RouteHeartbeatKeys(
                        RouteKeys.legacyStringKey(result.userId).getBytes(StandardCharsets.UTF_8),
                        RouteKeys.bucketKey(result.userId).getBytes(StandardCharsets.UTF_8),
                        result.userId.getBytes(StandardCharsets.UTF_8)),
                expiresAtMillis));
    }

    /**
     * 从握手请求解析客户端真实 IP：优先可信代理头 X-Forwarded-For（取首跳）/ X-Real-IP，
     * 否则回退到 TCP remoteAddress。仅在 trustProxyHeaders 开启时才采信代理头，避免直连伪造。
     */
    private void bindClientIp(ChannelHandlerContext ctx, FullHttpRequest request) {
        String clientIp = null;
        if (trustProxyHeaders) {
            String xff = request.headers().get("X-Forwarded-For");
            if (StringUtils.hasText(xff)) {
                int comma = xff.indexOf(',');
                clientIp = (comma > 0 ? xff.substring(0, comma) : xff).trim();
            }
            if (!StringUtils.hasText(clientIp)) {
                String realIp = request.headers().get("X-Real-IP");
                if (StringUtils.hasText(realIp)) {
                    clientIp = realIp.trim();
                }
            }
        }
        if (!StringUtils.hasText(clientIp) && ctx.channel().remoteAddress() instanceof InetSocketAddress addr) {
            clientIp = addr.getAddress() == null ? addr.getHostString() : addr.getAddress().getHostAddress();
        }
        if (StringUtils.hasText(clientIp)) {
            ctx.channel().attr(CLIENT_IP_ATTR).set(clientIp);
        }
    }

    /**
     * 注入后续业务处理器并从 Pipeline 移除自身
     */
    private void ensurePostAuthPipeline(ChannelHandlerContext ctx) {
        ChannelPipeline pipeline = ctx.pipeline();

        // 鉴权已完成，移除握手阶段的读超时。后续只由全局 HeartbeatTimeoutWheel 治理空闲；
        // 不再为每条连接创建 IdleStateHandler/定时任务，避免百万连接下重复的百万级定时对象。
        if (pipeline.get("handshake-timeout") != null) {
            pipeline.remove("handshake-timeout");
        }
        if (pipeline.get(HeartbeatLoginHandler.class) == null) {
            pipeline.addLast("heartbeatLogin", heartbeatLoginHandler);
        }
        if (pipeline.get(ClientInboundMessageHandler.class) == null) {
            pipeline.addLast("clientInbound", clientInboundMessageHandler);
        }
        heartbeatTimeoutWheel.register(ctx.channel());

        // 移除鉴权 Handler (已完成使命)
        try {
            pipeline.remove(this);
            log.debug("鉴权处理器已移除: event=connect.auth action=pipeline status=success channelId={}",
                    ctx.channel().id().asShortText());
        } catch (NoSuchElementException ignored) {
        }
    }

    private void sendUnauthorizedAndClose(ChannelHandlerContext ctx) {
        ctx.writeAndFlush(Unpooled.EMPTY_BUFFER).addListener(ChannelFutureListener.CLOSE);
    }

    private void closeOnFailure(ChannelHandlerContext ctx) {
        ctx.close();
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        log.error("AuthHandler 异常: event=connect.auth action=exception status=failed channelId={} reason={}",
                ctx.channel().id().asShortText(), cause.getMessage(), cause);
        closeOnFailure(ctx);
    }

    private String requestPath(String uri) {
        if (!StringUtils.hasText(uri)) {
            return "";
        }
        int queryIndex = uri.indexOf('?');
        return queryIndex >= 0 ? uri.substring(0, queryIndex) : uri;
    }

    /**
     * 鉴权结果封装
     */
    private record AuthResult(String userId, String deviceType, String token) {
        static final AuthResult INVALID = new AuthResult(null, null, null);

        boolean isValid() {
            return StringUtils.hasText(userId);
        }
    }

    private record AuthFields(String token, String deviceType) {
        private static final AuthFields EMPTY = new AuthFields(null, null);
    }
}
