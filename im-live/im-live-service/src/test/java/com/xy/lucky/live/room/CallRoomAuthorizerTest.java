package com.xy.lucky.live.room;

import com.xy.lucky.domain.po.ImGroupMemberPo;
import com.xy.lucky.live.call.CallSessionManager;
import com.xy.lucky.rpc.api.database.group.ImGroupMemberDubboService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CallRoomAuthorizerTest {

    private final ImGroupMemberDubboService groupMemberService = mock(ImGroupMemberDubboService.class);
    private final CallSessionManager callSessionManager = mock(CallSessionManager.class);
    private final CallRoomAuthorizer authorizer = new CallRoomAuthorizer(callSessionManager);

    @BeforeEach
    void setUp() {
        authorizer.setGroupMemberDubboService(groupMemberService);
    }

    private static ImGroupMemberPo member(short status) {
        return new ImGroupMemberPo().setMemberStatus(status);
    }

    @Test
    void p2pParticipantCanJoin() {
        // p2p 房间（call-p2p-<uuid>）由权威会话裁决参与者
        when(callSessionManager.isParticipant("call-p2p-abc", "1001")).thenReturn(true);
        assertTrue(authorizer.canJoin("call-p2p-abc", "1001"));
    }

    @Test
    void p2pOutsiderRejected() {
        // 第三方即便拿到不透明房间号，不在会话参与者里也不得入会（核心：防窃听）
        when(callSessionManager.isParticipant("call-p2p-abc", "3003")).thenReturn(false);
        assertFalse(authorizer.canJoin("call-p2p-abc", "3003"));
    }

    @Test
    void p2pRoomWithoutSessionRejected() {
        // 会话不存在（未发起/已清理）→ isParticipant=false → 拒绝
        when(callSessionManager.isParticipant(anyString(), anyString())).thenReturn(false);
        assertFalse(authorizer.canJoin("call-p2p-never-started", "1001"));
    }

    @Test
    void groupMemberCanJoin() {
        // 群房间 call-group-<groupId>-<uuid>：从房间号定位 groupId(88888)，正常成员放行
        when(groupMemberService.queryOne(eq(88888L), eq(1001L))).thenReturn(member((short) 1));
        assertTrue(authorizer.canJoin("call-group-88888-01JZ8W9R5H3BKM8NQ5JX0E4Z7C", "1001"));
    }

    @Test
    void legacyBareGroupIdStillWorks() {
        // 兼容历史裸 groupId（无前缀）
        when(groupMemberService.queryOne(eq(88888L), eq(1001L))).thenReturn(member((short) 1));
        assertTrue(authorizer.canJoin("88888", "1001"));
    }

    @Test
    void groupNonMemberRejected() {
        // 无此成员行 → 拒绝（房间号只定位群、不构成凭证；非成员一律拒签 token）
        when(groupMemberService.queryOne(anyLong(), anyLong())).thenReturn(null);
        assertFalse(authorizer.canJoin("call-group-88888-abc", "1001"));
    }

    @Test
    void groupExMemberRejected() {
        // 已退群(2)/已踢出(3)：成员行仍在但状态非正常 → 拒绝（queryOne 不筛 member_status）
        when(groupMemberService.queryOne(eq(88888L), eq(1001L))).thenReturn(member((short) 2));
        assertFalse(authorizer.canJoin("call-group-88888-abc", "1001"));
        when(groupMemberService.queryOne(eq(88888L), eq(2002L))).thenReturn(member((short) 3));
        assertFalse(authorizer.canJoin("call-group-88888-abc", "2002"));
    }

    @Test
    void groupServiceFailureFailsClosed() {
        // 群成员服务异常：fail-closed 拒绝，绝不放行
        when(groupMemberService.queryOne(anyLong(), anyLong())).thenThrow(new RuntimeException("dubbo down"));
        assertFalse(authorizer.canJoin("call-group-88888-abc", "1001"));
    }

    @Test
    void groupRoomWithNonNumericIdRejected() {
        // 群号/用户号非数值 → 无法解析成 groupId/userId，fail-closed
        assertFalse(authorizer.canJoin("im-group-88888", "1001"));
        assertFalse(authorizer.canJoin("88888", "abc"));
    }

    @Test
    void nullOrBlankRejected() {
        assertFalse(authorizer.canJoin(null, "1001"));
        assertFalse(authorizer.canJoin("call-p2p-abc", null));
        assertFalse(authorizer.canJoin("call-p2p-abc", "  "));
        assertFalse(authorizer.canJoin("  ", "1001"));
    }
}
