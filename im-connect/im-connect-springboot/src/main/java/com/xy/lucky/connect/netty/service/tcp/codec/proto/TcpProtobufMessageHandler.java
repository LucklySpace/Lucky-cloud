package com.xy.lucky.connect.netty.service.tcp.codec.proto;

import com.xy.lucky.connect.config.LogConstant;
import com.xy.lucky.connect.domain.proto.IMessageProto;
import com.xy.lucky.connect.utils.ProtoJsonUtils;
import com.xy.lucky.core.model.IMessageWrap;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import lombok.extern.slf4j.Slf4j;

/**
 * TCP Protobuf 消息编解码处理器。
 */
@Slf4j(topic = LogConstant.Netty)
@ChannelHandler.Sharable
public class TcpProtobufMessageHandler extends ChannelDuplexHandler {

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
        if (!(msg instanceof ByteBuf buf)) {
            ctx.fireChannelRead(msg);
            return;
        }

        try {
            byte[] bytes = new byte[buf.readableBytes()];
            buf.getBytes(buf.readerIndex(), bytes);
            IMessageProto.IMessageWrap proto = IMessageProto.IMessageWrap.parseFrom(bytes);
            ctx.fireChannelRead(toPojo(proto));
        } catch (Exception e) {
            log.warn("TCP Protobuf 解码失败，关闭连接: {}", e.getMessage());
            ctx.close();
        } finally {
            buf.release();
        }
    }

    @Override
    public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
        if (!(msg instanceof IMessageWrap<?> imMsg)) {
            ctx.write(msg, promise);
            return;
        }

        try {
            ByteBuf buf = Unpooled.wrappedBuffer(toProto(imMsg).toByteArray());
            ctx.write(buf, promise);
        } catch (Exception e) {
            log.warn("TCP Protobuf 编码失败: {}", e.getMessage());
            ctx.write(msg, promise);
        }
    }

    private IMessageWrap<Object> toPojo(IMessageProto.IMessageWrap proto) {
        IMessageWrap<Object> pojo = new IMessageWrap<>();
        pojo.setCode(proto.getCode());
        pojo.setToken(proto.getToken());
        pojo.setRequestId(proto.getRequestId());
        pojo.setTimestamp(proto.getTimestamp());
        pojo.setClientIp(proto.getClientIp());
        pojo.setUserAgent(proto.getUserAgent());
        pojo.setMessage(proto.getMessage());
        pojo.setDeviceName(proto.getDeviceName());
        pojo.setDeviceType(proto.getDeviceType());
        if (!proto.getMetadataMap().isEmpty()) {
            pojo.setMetadata(proto.getMetadataMap());
        }
        if (proto.hasData()) {
            pojo.setData(ProtoJsonUtils.unpackAny(proto.getData()));
        }
        return pojo;
    }

    private IMessageProto.IMessageWrap toProto(IMessageWrap<?> imMsg) {
        IMessageProto.IMessageWrap.Builder builder = IMessageProto.IMessageWrap.newBuilder();
        if (imMsg.getCode() != null) builder.setCode(imMsg.getCode());
        if (imMsg.getToken() != null) builder.setToken(imMsg.getToken());
        if (imMsg.getRequestId() != null) builder.setRequestId(imMsg.getRequestId());
        if (imMsg.getTimestamp() != null) builder.setTimestamp(imMsg.getTimestamp());
        if (imMsg.getClientIp() != null) builder.setClientIp(imMsg.getClientIp());
        if (imMsg.getUserAgent() != null) builder.setUserAgent(imMsg.getUserAgent());
        if (imMsg.getMessage() != null) builder.setMessage(imMsg.getMessage());
        if (imMsg.getDeviceName() != null) builder.setDeviceName(imMsg.getDeviceName());
        if (imMsg.getDeviceType() != null) builder.setDeviceType(imMsg.getDeviceType());
        if (imMsg.getMetadata() != null && !imMsg.getMetadata().isEmpty()) {
            builder.putAllMetadata(imMsg.getMetadata());
        }
        if (imMsg.getData() != null) {
            builder.setData(ProtoJsonUtils.packAny(imMsg.getData()));
        }
        return builder.build();
    }
}
