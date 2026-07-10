package com.xy.lucky.connect.netty.service.tcp.codec;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xy.lucky.connect.domain.proto.IMessageProto;
import com.xy.lucky.connect.utils.ProtoJsonUtils;
import com.xy.lucky.core.model.IMessageWrap;

/**
 * 下行消息编码的<b>单一实现</b>：出站编码器（Json/Protobuf）与广播路径共用。
 *
 * <p>广播（群消息扇出）需要「编码一次、多通道复用同一份字节」——若仍靠 pipeline 的
 * {@code MessageToMessageEncoder} 逐通道编码，同一条消息会被重复编码 M×D 次。故把编码抽到此处，
 * 由 {@code MessageUtils} 预编码成 ByteBuf 后逐通道写 {@code retainedDuplicate()}。
 * 输出为<b>不含长度前缀</b>的裸消息体，长度帧由 pipeline 的 {@code LengthFieldPrepender} 追加。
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
