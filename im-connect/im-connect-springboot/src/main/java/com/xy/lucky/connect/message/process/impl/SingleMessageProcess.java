package com.xy.lucky.connect.message.process.impl;

import com.xy.lucky.connect.channel.UserChannelMap;
import com.xy.lucky.connect.config.LogConstant;
import com.xy.lucky.connect.message.process.MessageProcess;
import com.xy.lucky.connect.utils.MessageUtils;
import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.core.model.IMessageWrap;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 私聊消息处理。扇出逻辑复用 {@link MessageUtils#fanOut}。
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
        try {
            // per-device 同步批带 targetDeviceGroup 时只投该设备槽；否则投全部通道（现状）
            MessageUtils.fanOut(messageWrap, typeName,
                    userId -> MessageUtils.resolveTargetChannels(userChannelMap, messageWrap, userId), log);
        } catch (Exception e) {
            log.error("[{}] 消息处理异常: ids={}, err={}", typeName, ids, e.getMessage(), e);
        }
    }

    @Override
    public IMessageType getSupportedType() {
        return IMessageType.SINGLE_MESSAGE;
    }
}
