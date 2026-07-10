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
 * 上行发送失败回执处理。
 * <p>
 * 上行消息在 message 服务异步处理失败（如禁言、校验不通过）时，由 message 服务定向回推给
 * 发送方的一条控制消息。此处仅负责把 wrap 写回目标用户在线通道，data 中携带 requestId + reason，
 * 客户端据此 reject 对应的发送 Promise 并提示用户。
 */
@Slf4j(topic = LogConstant.Message)
@Component
@RequiredArgsConstructor
public class SendFailedProcess implements MessageProcess<Object> {

    private final UserChannelMap userChannelMap;

    @Override
    public void dispose(IMessageWrap<Object> messageWrap) {
        List<String> ids = messageWrap.getIds();
        if (ids == null || ids.isEmpty()) {
            log.warn("[SEND_FAILED] 回执目标 ID 列表为空，忽略处理");
            return;
        }

        for (String userId : ids) {
            Collection<Channel> channels = userChannelMap.getChannelsByUser(userId);
            if (channels.isEmpty()) {
                log.debug("用户 {} 无在线通道，跳过 [SEND_FAILED] 回执", userId);
                continue;
            }
            for (Channel channel : channels) {
                if (!MessageUtils.pushIfWritable(channel, messageWrap)) {
                    log.warn("用户 {} 通道不可写或已失效，跳过 [SEND_FAILED] 回执推送", userId);
                }
            }
        }
    }

    @Override
    public IMessageType getSupportedType() {
        return IMessageType.SEND_FAILED;
    }
}
