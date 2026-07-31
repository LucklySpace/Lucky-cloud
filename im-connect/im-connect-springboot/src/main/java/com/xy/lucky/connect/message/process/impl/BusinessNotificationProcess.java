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
 * 业务实时通知下发（好友/群等业务状态变更）。
 * <p>
 * im-business 在好友请求、群邀请等业务事件发生时，经 pushRealtimeToUser 把 BusinessNotificationEvent
 * 广播给目标用户的所有在线设备。此处把 wrap（data 含 eventType 等）写回目标用户各通道，
 * 客户端据 eventType 刷新对应本地列表。与 {@link ReadCursorProcess}/{@link SendFailedProcess} 同构，
 * 扇出逻辑复用 {@link MessageUtils#fanOut}。
 */
@Slf4j(topic = LogConstant.Message)
@Component
@RequiredArgsConstructor
public class BusinessNotificationProcess implements MessageProcess<Object> {

    private final UserChannelMap userChannelMap;

    @Override
    public void dispose(IMessageWrap<Object> messageWrap) {
        MessageUtils.fanOut(messageWrap, getSupportedType().name(), userChannelMap::getChannelsByUser, log);
    }

    @Override
    public IMessageType getSupportedType() {
        return IMessageType.BUSINESS_NOTIFICATION;
    }
}
