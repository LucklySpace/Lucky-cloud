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
 * 业务实时通知下发（好友/群等业务状态变更）。
 * <p>
 * im-business 在好友请求、群邀请等业务事件发生时，经 pushRealtimeToUser 把 BusinessNotificationEvent
 * 广播给目标用户的所有在线设备。此处把 wrap（data 含 eventType 等）写回目标用户各通道，
 * 客户端据 eventType 刷新对应本地列表。与 {@link ReadCursorProcess}/{@link SendFailedProcess} 同构。
 */
@Slf4j(topic = LogConstant.Message)
@Component
@RequiredArgsConstructor
public class BusinessNotificationProcess implements MessageProcess<Object> {

    private final UserChannelMap userChannelMap;

    @Override
    public void dispose(IMessageWrap<Object> messageWrap) {
        List<String> ids = messageWrap.getIds();
        if (ids == null || ids.isEmpty()) {
            log.warn("[BUSINESS_NOTIFICATION] 目标 ID 列表为空，忽略");
            return;
        }
        for (String userId : ids) {
            Collection<Channel> channels = userChannelMap.getChannelsByUser(userId);
            if (channels.isEmpty()) {
                log.debug("用户 {} 无在线通道，跳过 [BUSINESS_NOTIFICATION] 下发", userId);
                continue;
            }
            for (Channel channel : channels) {
                if (!MessageUtils.pushIfWritable(channel, messageWrap)) {
                    log.warn("用户 {} 通道不可写或已失效，跳过 [BUSINESS_NOTIFICATION] 实时推送", userId);
                }
            }
        }
    }

    @Override
    public IMessageType getSupportedType() {
        return IMessageType.BUSINESS_NOTIFICATION;
    }
}
