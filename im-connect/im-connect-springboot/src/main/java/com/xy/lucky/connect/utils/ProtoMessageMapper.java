package com.xy.lucky.connect.utils;

import com.xy.lucky.connect.domain.proto.IMessageProto;
import com.xy.lucky.core.model.IMessageWrap;

/** IMessageWrap 的 Protobuf/领域对象唯一映射入口。 */
public final class ProtoMessageMapper {

    private ProtoMessageMapper() {
    }

    public static IMessageWrap<Object> toPojo(IMessageProto.IMessageWrap proto) {
        IMessageWrap<Object> message = new IMessageWrap<>();
        message.setCode(proto.getCode());
        message.setToken(proto.getToken());
        message.setRequestId(proto.getRequestId());
        message.setTimestamp(proto.getTimestamp());
        message.setClientIp(proto.getClientIp());
        message.setUserAgent(proto.getUserAgent());
        message.setMessage(proto.getMessage());
        message.setDeviceName(proto.getDeviceName());
        message.setDeviceType(proto.getDeviceType());
        if (!proto.getMetadataMap().isEmpty()) {
            message.setMetadata(proto.getMetadataMap());
        }
        if (proto.hasData()) {
            message.setData(ProtoJsonUtils.unpackAny(proto.getData()));
        }
        return message;
    }

    public static IMessageProto.IMessageWrap toProto(IMessageWrap<?> message) {
        IMessageProto.IMessageWrap.Builder builder = IMessageProto.IMessageWrap.newBuilder();
        if (message.getCode() != null) builder.setCode(message.getCode());
        if (message.getToken() != null) builder.setToken(message.getToken());
        if (message.getRequestId() != null) builder.setRequestId(message.getRequestId());
        if (message.getTimestamp() != null) builder.setTimestamp(message.getTimestamp());
        if (message.getClientIp() != null) builder.setClientIp(message.getClientIp());
        if (message.getUserAgent() != null) builder.setUserAgent(message.getUserAgent());
        if (message.getMessage() != null) builder.setMessage(message.getMessage());
        if (message.getDeviceName() != null) builder.setDeviceName(message.getDeviceName());
        if (message.getDeviceType() != null) builder.setDeviceType(message.getDeviceType());
        if (message.getMetadata() != null && !message.getMetadata().isEmpty()) {
            builder.putAllMetadata(message.getMetadata());
        }
        if (message.getData() != null) {
            builder.setData(ProtoJsonUtils.packAny(message.getData()));
        }
        return builder.build();
    }
}
