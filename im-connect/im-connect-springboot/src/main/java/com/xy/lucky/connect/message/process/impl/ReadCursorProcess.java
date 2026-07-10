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
 * 已读游标更新下发（多端已读同步）。
 * <p>
 * 用户在任一设备读消息后，im-business 通过 pushRealtimeToUser 把已读游标广播给该用户的所有在线设备。
 * 此处把 wrap（data 含 sessionId/toId/chatType/readSeq/unread）写回目标用户各通道，客户端据此清除未读。
 */
@Slf4j(topic = LogConstant.Message)
@Component
@RequiredArgsConstructor
public class ReadCursorProcess implements MessageProcess<Object> {

    private final UserChannelMap userChannelMap;

    @Override
    public void dispose(IMessageWrap<Object> messageWrap) {
        List<String> ids = messageWrap.getIds();
        if (ids == null || ids.isEmpty()) {
            log.warn("[READ_CURSOR_UPDATED] 目标 ID 列表为空，忽略");
            return;
        }
        for (String userId : ids) {
            Collection<Channel> channels = userChannelMap.getChannelsByUser(userId);
            if (channels.isEmpty()) {
                continue;
            }
            for (Channel channel : channels) {
                if (!MessageUtils.pushIfWritable(channel, messageWrap)) {
                    log.warn("用户 {} 通道不可写或已失效，跳过 [READ_CURSOR_UPDATED] 实时推送", userId);
                }
            }
        }
    }

    @Override
    public IMessageType getSupportedType() {
        return IMessageType.READ_CURSOR_UPDATED;
    }
}
