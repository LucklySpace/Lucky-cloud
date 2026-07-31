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

/**
 * 上行发送失败回执处理。
 * <p>
 * 上行消息在 message 服务异步处理失败（如禁言、校验不通过）时，由 message 服务定向回推给
 * 发送方的一条控制消息。此处仅负责把 wrap 写回目标用户在线通道，data 中携带 requestId + reason，
 * 客户端据此 reject 对应的发送 Promise 并提示用户。扇出逻辑复用 {@link MessageUtils#fanOut}。
 */
@Slf4j(topic = LogConstant.Message)
@Component
@RequiredArgsConstructor
public class SendFailedProcess implements MessageProcess<Object> {

    private final UserChannelMap userChannelMap;

    @Override
    public void dispose(IMessageWrap<Object> messageWrap) {
        MessageUtils.fanOut(messageWrap, getSupportedType().name(), userChannelMap::getChannelsByUser, log);
    }

    @Override
    public IMessageType getSupportedType() {
        return IMessageType.SEND_FAILED;
    }
}
