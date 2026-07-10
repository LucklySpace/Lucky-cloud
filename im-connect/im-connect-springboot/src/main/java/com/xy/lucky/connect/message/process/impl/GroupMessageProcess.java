package com.xy.lucky.connect.message.process.impl;

import com.xy.lucky.connect.channel.UserChannelMap;
import com.xy.lucky.connect.config.LogConstant;
import com.xy.lucky.connect.config.properties.NettyProperties;
import com.xy.lucky.connect.message.process.MessageProcess;
import com.xy.lucky.connect.netty.service.tcp.codec.MessageCodec;
import com.xy.lucky.connect.utils.MessageUtils;
import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.core.model.IMessageWrap;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;

/**
 * 群聊消息处理。
 *
 * <p>扇出优化：同一条消息对本 broker 上的 M 个用户 × D 个设备只<b>编码一次</b>，
 * 逐通道写 {@code retainedDuplicate()}；否则 pipeline 的出站编码器会把它重复编码 M×D 次。
 */
@Slf4j(topic = LogConstant.Message)
@Component
@RequiredArgsConstructor
public class GroupMessageProcess implements MessageProcess<Object> {

    private final UserChannelMap userChannelMap;
    private final NettyProperties nettyProperties;

    @Override
    public void dispose(IMessageWrap<Object> messageWrap) {
        String typeName = getSupportedType().name();
        List<String> ids = messageWrap.getIds();

        if (log.isDebugEnabled()) {
            log.debug("接收 [{}] 消息, 目标用户数 {}", typeName, ids != null ? ids.size() : 0);
        }

        if (ids == null || ids.isEmpty()) {
            log.warn("[{}] 消息目标 ID 列表为空，忽略处理", typeName);
            return;
        }

        ByteBuf encoded;
        try {
            encoded = Unpooled.wrappedBuffer(MessageCodec.encode(messageWrap, nettyProperties.getProtocol()));
        } catch (Exception e) {
            log.error("[{}] 消息编码失败，放弃推送: userIds={}, err={}", typeName, ids, e.getMessage(), e);
            return;
        }

        try {
            for (String userId : ids) {
                Collection<Channel> channels = userChannelMap.getChannelsByUser(userId);
                if (channels.isEmpty()) {
                    log.debug("用户 {} 在线通道为空，无法推送 [{}] 消息", userId, typeName);
                    continue;
                }

                for (Channel channel : channels) {
                    // 背压：channel 不可写(慢消费者逼近高水位)时跳过实时推送，客户端按 sequence 补齐
                    if (!MessageUtils.pushIfWritable(channel, encoded)) {
                        log.warn("用户 {} 通道不可写或已失效，跳过 [{}] 实时推送(将由客户端补齐)", userId, typeName);
                    }
                }
            }
        } catch (Exception e) {
            log.error("[{}] 消息处理异常: userId={}, err={}", typeName, ids, e.getMessage(), e);
        } finally {
            // 每次实际写出都 retainedDuplicate()，此处释放预编码的原始引用
            encoded.release();
        }
    }

    @Override
    public IMessageType getSupportedType() {
        return IMessageType.GROUP_MESSAGE;
    }
}
