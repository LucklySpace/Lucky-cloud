package com.xy.lucky.connect.message.process.impl;

import com.xy.lucky.connect.channel.UserChannelMap;
import com.xy.lucky.connect.config.LogConstant;
import com.xy.lucky.connect.message.process.MessageProcess;
import com.xy.lucky.connect.utils.MessageUtils;
import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.core.model.IMessageWrap;
import io.netty.channel.Channel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;

/**
 * 私聊消息处理
 */
@Slf4j(topic = LogConstant.Message)
@Component
@RequiredArgsConstructor
public class SingleMessageProcess implements MessageProcess<Object> {

    private final UserChannelMap userChannelMap;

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

        try {
            for (String userId : ids) {
                // per-device 同步批带 targetDeviceGroup 时只投该设备槽；否则投全部通道（现状）
                Collection<Channel> channels = MessageUtils.resolveTargetChannels(userChannelMap, messageWrap, userId);
                if (channels.isEmpty()) {
                    log.debug("用户 {} 在线通道为空，无法推送 [{}] 消息", userId, typeName);
                    continue;
                }

                for (Channel channel : channels) {
                    // 背压：channel 不可写(慢消费者逼近高水位)时跳过实时推送，客户端按 sequence 补齐
                    if (!MessageUtils.pushIfWritable(channel, messageWrap)) {
                        log.warn("用户 {} 通道不可写或已失效，跳过 [{}] 实时推送(将由客户端补齐)", userId, typeName);
                    }
                }
            }
        } catch (Exception e) {
            log.error("[{}] 消息处理异常: userId={}, err={}", typeName, ids, e.getMessage(), e);
        }
    }

    @Override
    public IMessageType getSupportedType() {
        return IMessageType.SINGLE_MESSAGE;
    }
}
