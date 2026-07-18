package com.xy.lucky.connect.message.process.impl;

import com.xy.lucky.connect.channel.UserChannelMap;
import com.xy.lucky.connect.message.process.MessageProcess;
import com.xy.lucky.core.enums.IMDeviceType;
import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.core.model.IMessageWrap;
import io.netty.channel.Channel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 强制下线处理（用户在「已登录设备」里点退出、或后台踢人）。
 *
 * <p>踢人指令经 MQ 广播到该用户所有 broker，只有真正持有该端连接的 connect 节点会命中并执行。
 *
 * <p><b>为什么要先下发 104 再关闭</b>：若只 {@code close()} 连接，被踢端只会看到一次普通断线，
 * 客户端的自动重连随即把它重新登录上来——设备列表里那台「退了又立刻回来」，表现为退不掉。
 * 故必须先推一条 FORCE_LOGOUT(104)：客户端据此走「被踢下线」分支（清会话、回登录页、不重连），
 * 待其真正 flush 出去后再关闭连接。这与同组顶替登录时 {@code safeKickAndClose} 的处理一致。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ForceLogoutProcess implements MessageProcess<Object> {

    private final UserChannelMap userChannelMap;

    @Override
    public void dispose(IMessageWrap<Object> messageWrap) {
        List<String> ids = messageWrap.getIds();
        if (ids == null || ids.isEmpty()) {
            return;
        }

        String deviceType = messageWrap.getDeviceType();
        IMDeviceType targetType = IMDeviceType.ofOrDefault(deviceType, IMDeviceType.WEB);
        String reason = messageWrap.getMessage();

        for (String userId : ids) {
            Channel channel = userChannelMap.getChannel(userId, targetType);
            if (channel == null || !channel.isActive()) {
                // 该端不在本节点（广播到全节点时的常态）或已断开：无需处理
                continue;
            }
            log.info("执行强制下线指令: userId={}, deviceType={}", userId, deviceType);

            IMessageWrap<Object> kick = new IMessageWrap<>()
                    .setCode(IMessageType.FORCE_LOGOUT.getCode())
                    .setMessage(reason != null ? reason : "您的账号已在该设备退出登录");
            // 关键：待 104 真正写出后再关闭。close() 会触发 LoginHandler#handlerRemoved →
            // ChannelCleanupHelper 清理内存映射与 Redis 注册表，故此处无需再调 removeChannel。
            channel.writeAndFlush(kick).addListener(future -> channel.close());
        }
    }

    @Override
    public IMessageType getSupportedType() {
        return IMessageType.FORCE_LOGOUT;
    }
}
