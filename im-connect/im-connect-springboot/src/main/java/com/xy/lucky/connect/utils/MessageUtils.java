package com.xy.lucky.connect.utils;

import com.xy.lucky.core.model.IMessageWrap;
import io.netty.buffer.ByteBuf;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;

public class MessageUtils {

    /**
     * 背压感知的下行推送：仅当 channel 处于活跃且可写(未超出高水位)时才 writeAndFlush。
     * <p>
     * 慢消费者会使出站缓冲逼近高水位并令 {@code isWritable()} 变 false，此时跳过实时推送，
     * 避免出站缓冲无上限堆积导致 OOM。被跳过的消息已在 im-message 侧持久化，客户端重连后按
     * sequence 补齐，故跳过是安全的降级。使用 voidPromise 省去 promise 分配（fire-and-forget）。
     *
     * @return true 已提交写；false 因不活跃或不可写而跳过
     */
    public static boolean pushIfWritable(Channel channel, IMessageWrap<?> msg) {
        if (channel == null || !channel.isActive() || !channel.isWritable()) {
            return false;
        }
        channel.writeAndFlush(msg, channel.voidPromise());
        return true;
    }

    /**
     * 广播用的预编码推送：调用方先用 {@code MessageCodec} 把同一条消息编码<b>一次</b>成 {@code encoded}，
     * 再对每个通道调用本方法，避免出站编码器逐通道重复编码（群扇出为 M 用户 × D 设备次）。
     * <p>
     * 仅在确实要写出时才 {@code retainedDuplicate()}（各通道独立读指针、共享底层内存，由 pipeline 写完释放）；
     * 跳过时不增加引用计数。<b>原始 {@code encoded} 的释放由调用方负责</b>（典型为 try/finally 中 release 一次）。
     *
     * @return true 已提交写；false 因不活跃或不可写而跳过（背压降级，语义同上）
     */
    public static boolean pushIfWritable(Channel channel, ByteBuf encoded) {
        if (channel == null || encoded == null || !channel.isActive() || !channel.isWritable()) {
            return false;
        }
        channel.writeAndFlush(encoded.retainedDuplicate(), channel.voidPromise());
        return true;
    }

    public static boolean sendError(ChannelHandlerContext ctx, Integer code, String errorInfo) {
        return send(ctx, IMessageWrap.builder().code(code).data(errorInfo).build());
    }

    public static boolean send(ChannelHandlerContext ctx, IMessageWrap msg) {
        if (ctx == null || msg == null || !ctx.channel().isOpen()) {
            return false;
        }
        ctx.channel().writeAndFlush(msg);
        return true;
    }

    public static void close(ChannelHandlerContext ctx) {
        ctx.close();
    }

}
