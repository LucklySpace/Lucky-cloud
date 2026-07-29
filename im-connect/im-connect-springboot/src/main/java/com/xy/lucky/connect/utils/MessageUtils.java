package com.xy.lucky.connect.utils;

import com.xy.lucky.connect.channel.UserChannelMap;
import com.xy.lucky.core.enums.IMDeviceType;
import com.xy.lucky.core.model.IMessageWrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;

import java.util.Collection;

public class MessageUtils {

    /**
     * 解析下行目标通道：{@code targetDeviceGroup} 非空且合法时只取该用户对应设备槽的通道
     * （per-device 同步批「按槽推」），否则取该用户全部在线通道（现状，零变化）。
     */
    public static Collection<Channel> resolveTargetChannels(UserChannelMap userChannelMap,
                                                            IMessageWrap<?> wrap, String userId) {
        IMDeviceType.DeviceGroup group = IMDeviceType.parseGroupOrNull(wrap.getTargetDeviceGroup());
        return group != null
                ? userChannelMap.getChannelsByUserAndGroup(userId, group)
                : userChannelMap.getChannelsByUser(userId);
    }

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
