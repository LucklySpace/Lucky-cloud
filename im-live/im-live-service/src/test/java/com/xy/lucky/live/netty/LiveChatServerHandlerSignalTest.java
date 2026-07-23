package com.xy.lucky.live.netty;

import com.xy.lucky.live.entity.Message;
import com.xy.lucky.live.entity.Room;
import com.xy.lucky.live.entity.User;
import com.xy.lucky.live.room.CallRoomManager;
import io.netty.channel.Channel;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 校验 SIGNAL/UPDATE 的房间成员鉴权：未入会的鉴权用户不得对任意 roomId 注入信令/状态更新。
 */
class LiveChatServerHandlerSignalTest {

    private LiveChatServerHandler handlerWith(Room room) throws Exception {
        LiveChatServerHandler handler = new LiveChatServerHandler();
        CallRoomManager roomManager = mock(CallRoomManager.class);
        when(roomManager.getRoom(anyString())).thenReturn(room);
        Field f = LiveChatServerHandler.class.getDeclaredField("roomManager");
        f.setAccessible(true);
        f.set(handler, roomManager);
        return handler;
    }

    private static Channel activeChannel() {
        Channel ch = mock(Channel.class);
        when(ch.isActive()).thenReturn(true);
        return ch;
    }

    private static Message signal(String roomId, String userId) {
        Message m = new Message();
        m.setType("signal");
        m.setRoomId(roomId);
        m.setUserId(userId);
        return m;
    }

    private void invoke(LiveChatServerHandler h, String method, String roomId, String userId, Message m) throws Exception {
        Method mth = LiveChatServerHandler.class.getDeclaredMethod(method, String.class, String.class, Message.class);
        mth.setAccessible(true);
        mth.invoke(h, roomId, userId, m);
    }

    @Test
    void nonMemberSignalDropped() throws Exception {
        Channel memberCh = activeChannel();
        Room room = new Room("88888");
        room.addUser(new User("1001", memberCh)); // 房间里只有 1001
        LiveChatServerHandler handler = handlerWith(room);

        invoke(handler, "onSignal", "88888", "2002", signal("88888", "2002")); // 2002 未入会

        // 非成员注入被拒 → 房内成员不应收到任何写
        verify(memberCh, never()).writeAndFlush(any());
    }

    @Test
    void memberSignalBroadcastToOthersExcludingSelf() throws Exception {
        Channel senderCh = activeChannel();
        Channel peerCh = activeChannel();
        Room room = new Room("88888");
        room.addUser(new User("1001", senderCh));
        room.addUser(new User("2002", peerCh));
        LiveChatServerHandler handler = handlerWith(room);

        Message m = signal("88888", "1001");
        invoke(handler, "onSignal", "88888", "1001", m);

        verify(peerCh, times(1)).writeAndFlush(m);       // 转发给其他成员
        verify(senderCh, never()).writeAndFlush(any());  // 排除发送者自己
    }

    @Test
    void nonMemberUpdateDropped() throws Exception {
        Channel memberCh = activeChannel();
        Room room = new Room("88888");
        room.addUser(new User("1001", memberCh));
        LiveChatServerHandler handler = handlerWith(room);

        invoke(handler, "onUpdate", "88888", "2002", signal("88888", "2002")); // 2002 未入会

        verify(memberCh, never()).writeAndFlush(any());
    }
}
