package com.xy.lucky.connect.netty.service.tcp.codec.json;

import com.xy.lucky.connect.config.LogConstant;
import com.xy.lucky.connect.message.EncodedDownlink;
import com.xy.lucky.connect.utils.JacksonUtil;
import com.xy.lucky.core.model.IMessageWrap;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufInputStream;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import lombok.extern.slf4j.Slf4j;

import java.nio.charset.StandardCharsets;

/**
 * TCP JSON 消息编解码处理器（双工）
 * <p>
 * - 读取时：从 ByteBuf 解码为 IMessageWrap POJO
 * - 写入时：将 IMessageWrap POJO 编码为 ByteBuf
 * <p>
 * 注意：前置 pipeline 应添加 LengthFieldBasedFrameDecoder 与 LengthFieldPrepender 进行帧处理
 */
@Slf4j(topic = LogConstant.Netty)
@ChannelHandler.Sharable
public class TcpJsonMessageHandler extends ChannelDuplexHandler {

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
        if (msg instanceof ByteBuf buf) {
            try {
                int len = buf.readableBytes();
                // 直接从 ByteBuf 字节流解析（Jackson UTF-8 流式 parser），
                // 省去「整帧 byte[] 拷贝 + String 物化」两次中间分配（纯 JSON，与 im-message MQ 载荷、proto 路径约定一致）
                IMessageWrap<?> pojo = JacksonUtil.parsePlainObject(new ByteBufInputStream(buf), IMessageWrap.class);
                if (pojo != null) {
                    ctx.fireChannelRead(pojo);
                } else {
                    log.warn("TCP JSON 解码结果为空: event=tcp.codec action=decode protocol=json status=failed channelId={} payloadSize={}",
                            ctx.channel().id().asShortText(), len);
                }
            } catch (Exception e) {
                log.error("TCP JSON 解码失败: event=tcp.codec action=decode protocol=json status=failed channelId={} reason={}",
                        ctx.channel().id().asShortText(), e.getMessage(), e);
                // 解析失败，可选择关闭连接或丢弃
            } finally {
                // 释放 ByteBuf
                buf.release();
            }
        } else if (msg instanceof IMessageWrap<?> pojo) {
            // 已经是 POJO，直接传递
            ctx.fireChannelRead(pojo);
        } else {
            // 未知类型，传递给下一个 Handler
            ctx.fireChannelRead(msg);
        }
    }

    @Override
    public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
        // 扇出共享编码：UTF-8 字节只编码一次，逐通道零拷贝装帧
        if (msg instanceof EncodedDownlink shared) {
            byte[] bytes = shared.jsonBytes();
            if (bytes == null) {
                // 编码失败即丢弃（已持久化，客户端按 sequence 补齐），POJO 下传会被帧编码器拒绝
                log.error("TCP JSON 共享编码失败，丢弃该通道本次下行: event=tcp.codec action=encode protocol=json status=failed channelId={} requestId={}",
                        ctx.channel().id().asShortText(), shared.wrap().getRequestId());
                promise.trySuccess();
                return;
            }
            ctx.write(Unpooled.wrappedBuffer(bytes), promise);
            return;
        }
        if (msg instanceof IMessageWrap<?> imMsg) {
            try {
                String json = JacksonUtil.toPlainJSONString(imMsg);
                if (json != null) {
                    byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
                    ByteBuf buf = Unpooled.wrappedBuffer(bytes);
                    ctx.write(buf, promise);
                } else {
                    log.warn("TCP JSON 编码结果为空: event=tcp.codec action=encode protocol=json status=failed channelId={}",
                            ctx.channel().id().asShortText());
                    ctx.write(msg, promise);
                }
            } catch (Exception e) {
                log.error("TCP JSON 编码失败: event=tcp.codec action=encode protocol=json status=failed channelId={} reason={}",
                        ctx.channel().id().asShortText(), e.getMessage(), e);
                ctx.write(msg, promise);
            }
        } else {
            // 非 IMessageWrap，直接传递
            ctx.write(msg, promise);
        }
    }

}
