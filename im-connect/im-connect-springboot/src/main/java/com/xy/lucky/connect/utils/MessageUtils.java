package com.xy.lucky.connect.utils;

import com.xy.lucky.connect.channel.UserChannelMap;
import com.xy.lucky.connect.config.LogConstant;
import com.xy.lucky.connect.message.EncodedDownlink;
import com.xy.lucky.core.enums.IMDeviceType;
import com.xy.lucky.core.model.IMessageWrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Collection;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;

public class MessageUtils {

    private static final Logger LOG = LoggerFactory.getLogger(LogConstant.Message);
    private static final AtomicLong DROPPED_UNWRITABLE = new AtomicLong();

    /**
     * 下行扇出：对 {@code wrap.getIds()} 的每个用户用 {@code resolver} 解析目标通道，并逐通道背压推送。
     * <p>
     * 抽取自各 {@code MessageProcess} 下行处理器的同构循环：空 ID 列表忽略、无在线通道跳过、
     * 通道不可写(高水位)跳过由客户端按 sequence 补齐。类型标签统一取 {@code typeName}
     * （即 {@code getSupportedType().name()}）。<b>不含 try/catch</b>——异常传播 vs 吞并的语义由调用方保留
     * （原本包外层 try/catch 的处理器继续包，保证「异常不外抛」的 containment 语义不变）。
     *
     * @param resolver 用户 ID → 目标通道集合（区分 {@code resolveTargetChannels} 与 {@code getChannelsByUser}）
     */
    public static void fanOut(IMessageWrap<?> wrap, String typeName,
                              Function<String, Collection<Channel>> resolver, Logger log) {
        List<String> ids = wrap.getIds();
        if (ids == null || ids.isEmpty()) {
            log.warn("下行扇出跳过: event=connect.downlink action=fanout status=skipped type={} requestId={} reason=empty_targets",
                    typeName, wrap.getRequestId());
            return;
        }
        // 编码一次、字节共享：所有目标通道共用同一个载体，协议编解码器首次写出时编码并缓存，
        // 其余通道零拷贝复用（见 EncodedDownlink 的线程模型说明）。
        EncodedDownlink shared = new EncodedDownlink(wrap);
        for (String userId : ids) {
            Collection<Channel> channels = resolver.apply(userId);
            if (channels.isEmpty()) {
                log.debug("下行扇出跳过: event=connect.downlink action=fanout status=skipped type={} requestId={} userId={} reason=offline",
                        typeName, wrap.getRequestId(), userId);
                continue;
            }
            for (Channel channel : channels) {
                if (!pushIfWritable(channel, shared)) {
                    log.warn("下行扇出跳过: event=connect.downlink action=fanout status=skipped type={} requestId={} userId={} channelId={} reason=channel_not_writable",
                            typeName, wrap.getRequestId(), userId,
                            channelId(channel));
                }
            }
        }
    }

    private static String channelId(Channel channel) {
        return channel == null || channel.id() == null ? null : channel.id().asShortText();
    }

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
     * @param msg 下行消息：{@link EncodedDownlink}（扇出共享编码）或 {@link IMessageWrap}（单发）
     * @return true 已提交写；false 因不活跃或不可写而跳过
     */
    public static boolean pushIfWritable(Channel channel, Object msg) {
        if (channel == null || !channel.isActive() || !channel.isWritable()) {
            return false;
        }
        channel.writeAndFlush(msg, channel.voidPromise());
        return true;
    }

    public static boolean sendError(ChannelHandlerContext ctx, Integer code, String errorInfo) {
        return send(ctx, IMessageWrap.builder().code(code).data(errorInfo).build());
    }

    /**
     * 控制面回包（PONG/登录响应/错误码）：与 {@link #pushIfWritable} 同一背压口径——通道不可写（出站缓冲已到
     * 高水位）时丢弃并记数，不再往缓冲里堆。PONG 丢一次无碍（下个心跳再回），登录响应/错误码由客户端超时兜底。
     *
     * @return true 已提交写；false 因未打开/不可写而丢弃
     */
    public static boolean send(ChannelHandlerContext ctx, IMessageWrap msg) {
        if (ctx == null || msg == null || !ctx.channel().isOpen()) {
            return false;
        }
        Channel channel = ctx.channel();
        if (!channel.isWritable()) {
            long total = DROPPED_UNWRITABLE.incrementAndGet();
            LOG.debug("控制面回包因通道不可写丢弃: event=connect.downlink action=send status=dropped reason=channel_not_writable code={} channelId={} dropped={}",
                    msg.getCode(), channelId(channel), total);
            return false;
        }
        // fire-and-forget：调用方从不消费写结果，voidPromise 省去每次写的 promise 分配
        channel.writeAndFlush(msg, channel.voidPromise());
        return true;
    }

    /** {@link #send} 因通道不可写而丢弃的次数（监控/诊断）。 */
    public static long getDroppedUnwritable() {
        return DROPPED_UNWRITABLE.get();
    }

}
