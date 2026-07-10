package com.xy.lucky.connect.netty.service.tcp.codec;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xy.lucky.connect.domain.proto.IMessageProto;
import com.xy.lucky.connect.utils.ProtoJsonUtils;
import com.xy.lucky.core.model.IMessageWrap;

/**
 * TCP 下行消息编码实现。
 *
 * <p>输出为<b>不含长度前缀</b>的裸消息体，长度帧由 TCP pipeline 的
 * {@code LengthFieldPrepender} 追加。WebSocket 下行必须写 {@code IMessageWrap}，
 * 由 WebSocket 出站处理器封装为 {@code TextWebSocketFrame}/{@code BinaryWebSocketFrame}。
 */
public final class MessageCodec {

    /** 与 JsonMessageEncoder 历史行为保持一致（默认 ObjectMapper）。 */
    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** 协议标识：与 NettyProperties.protocol / TCPSocketTemplate 的 PROTOCOL_MAP 键一致。 */
    public static final String PROTOCOL_PROTO = "proto";

    private MessageCodec() {
    }

    /** 按协议编码；未知协议回退 JSON（与 pipeline 的 getOrDefault("json") 一致）。 */
    public static byte[] encode(IMessageWrap<?> msg, String protocol) throws Exception {
        return PROTOCOL_PROTO.equalsIgnoreCase(protocol) ? encodeProto(msg) : encodeJson(msg);
    }

    public static byte[] encodeJson(IMessageWrap<?> msg) throws Exception {
        return MAPPER.writeValueAsBytes(msg);
    }

    public static byte[] encodeProto(IMessageWrap<?> msg) {
        IMessageProto.IMessageWrap.Builder builder = IMessageProto.IMessageWrap.newBuilder();

        /* 1. 基础字段 */
        if (msg.getCode() != null) builder.setCode(msg.getCode());
        if (msg.getToken() != null) builder.setToken(msg.getToken());
        if (msg.getRequestId() != null) builder.setRequestId(msg.getRequestId());
        if (msg.getTimestamp() != null) builder.setTimestamp(msg.getTimestamp());
        if (msg.getClientIp() != null) builder.setClientIp(msg.getClientIp());
        if (msg.getUserAgent() != null) builder.setUserAgent(msg.getUserAgent());
        if (msg.getMetadata() != null && !msg.getMetadata().isEmpty()) {
            builder.putAllMetadata(msg.getMetadata());
        }

        /* 2. data -> Any（万能处理） */
        Object data = msg.getData();
        if (data != null) {
            builder.setData(ProtoJsonUtils.packAny(data));
        }

        return builder.build().toByteArray();
    }
}
