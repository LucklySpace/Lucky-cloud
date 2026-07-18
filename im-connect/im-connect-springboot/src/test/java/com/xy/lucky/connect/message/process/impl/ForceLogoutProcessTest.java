package com.xy.lucky.connect.message.process.impl;

import com.xy.lucky.connect.channel.UserChannelMap;
import com.xy.lucky.core.enums.IMDeviceType;
import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.core.model.IMessageWrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 强制下线：必须**先下发 104、待其 flush 后再关闭**。
 *
 * <p>这是真实事故的回归：早先只 {@code close()} 连接，被踢端把它当普通断线 → 自动重连 →
 * 设备列表里那台「退了又立刻回来」，用户看到的就是「退不掉」。只有先推 FORCE_LOGOUT(104)，
 * 客户端才知道是被踢、走登出而不重连。谁把它改回 removeChannel/直接 close，本测试就红。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ForceLogoutProcessTest {

    @Mock
    private UserChannelMap userChannelMap;
    @Mock
    private Channel channel;
    @Mock
    private ChannelFuture writeFuture;

    private ForceLogoutProcess process;

    @BeforeEach
    void setUp() {
        process = new ForceLogoutProcess(userChannelMap);
        when(channel.writeAndFlush(any())).thenReturn(writeFuture);
    }

    private IMessageWrap<Object> kickWrap(String userId, String deviceType) {
        return new IMessageWrap<>()
                .setCode(IMessageType.FORCE_LOGOUT.getCode())
                .setIds(List.of(userId))
                .setDeviceType(deviceType);
    }

    /** 命中本节点的目标端：先写 104，再挂 close 监听（flush 完成后才关）。 */
    @Test
    void shouldPush104ThenCloseAfterFlush() {
        // deviceType "ios" 归 MOBILE 组
        when(userChannelMap.getChannel("u1", IMDeviceType.ofOrDefault("ios", IMDeviceType.WEB)))
                .thenReturn(channel);
        when(channel.isActive()).thenReturn(true);

        process.dispose(kickWrap("u1", "ios"));

        // 1. 下发的必须是 FORCE_LOGOUT(104)——客户端据此走登出而非重连
        ArgumentCaptor<IMessageWrap<?>> sent = ArgumentCaptor.forClass(IMessageWrap.class);
        verify(channel).writeAndFlush(sent.capture());
        assertThat(sent.getValue().getCode()).isEqualTo(IMessageType.FORCE_LOGOUT.getCode());

        // 2. 关闭必须挂在写出完成之后，而不是立刻 close（否则 104 可能没 flush 出去就断了）
        verify(writeFuture).addListener(any());
        verify(channel, never()).close();
    }

    /** 该端不在本节点（广播到全节点时的常态）：不发不关，直接跳过。 */
    @Test
    void shouldSkipWhenChannelNotOnThisNode() {
        when(userChannelMap.getChannel(any(), any())).thenReturn(null);

        process.dispose(kickWrap("u1", "ios"));

        verify(channel, never()).writeAndFlush(any());
        verify(channel, never()).close();
    }

    @Test
    void shouldSkipWhenChannelInactive() {
        when(userChannelMap.getChannel(any(), any())).thenReturn(channel);
        when(channel.isActive()).thenReturn(false);

        process.dispose(kickWrap("u1", "ios"));

        verify(channel, never()).writeAndFlush(any());
    }

    @Test
    void shouldSupportForceLogoutType() {
        assertThat(process.getSupportedType()).isEqualTo(IMessageType.FORCE_LOGOUT);
    }
}
