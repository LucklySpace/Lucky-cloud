package com.xy.lucky.live.room;

import com.xy.lucky.domain.po.ImGroupMemberPo;
import com.xy.lucky.rpc.api.database.group.ImGroupMemberDubboService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CallRoomAuthorizerTest {

    private final ImGroupMemberDubboService groupMemberService = mock(ImGroupMemberDubboService.class);
    private final CallRoomAuthorizer authorizer = new CallRoomAuthorizer();

    @BeforeEach
    void setUp() {
        authorizer.setGroupMemberDubboService(groupMemberService);
    }

    private static ImGroupMemberPo member(short status) {
        return new ImGroupMemberPo().setMemberStatus(status);
    }

    @Test
    void p2pParticipantsCanJoin() {
        // 房间号 p2p-<两 id 字典序>，两端都应可入会
        assertTrue(authorizer.canJoin("p2p-1001-2002", "1001"));
        assertTrue(authorizer.canJoin("p2p-1001-2002", "2002"));
    }

    @Test
    void p2pOutsiderRejected() {
        // 第三方猜出房间号也不得入会（核心：防窃听）
        assertFalse(authorizer.canJoin("p2p-1001-2002", "3003"));
    }

    @Test
    void malformedP2pRoomRejected() {
        assertFalse(authorizer.canJoin("p2p-1001", "1001"));        // 缺一个 id
        assertFalse(authorizer.canJoin("p2p-1001-2002-3003", "1001")); // 多段
        assertFalse(authorizer.canJoin("p2p-", "1001"));
    }

    @Test
    void groupMemberCanJoin() {
        // 群房间：roomId 即 groupId；正常成员放行
        when(groupMemberService.queryOne(eq(88888L), eq(1001L))).thenReturn(member((short) 1));
        assertTrue(authorizer.canJoin("88888", "1001"));
    }

    @Test
    void groupNonMemberRejected() {
        // 无此成员行 → 拒绝（防非成员猜群号入会窃听）
        when(groupMemberService.queryOne(anyLong(), anyLong())).thenReturn(null);
        assertFalse(authorizer.canJoin("88888", "1001"));
    }

    @Test
    void groupExMemberRejected() {
        // 已退群(2)/已踢出(3)：成员行仍在但状态非正常 → 拒绝（queryOne 不筛 member_status）
        when(groupMemberService.queryOne(eq(88888L), eq(1001L))).thenReturn(member((short) 2));
        assertFalse(authorizer.canJoin("88888", "1001"));
        when(groupMemberService.queryOne(eq(88888L), eq(2002L))).thenReturn(member((short) 3));
        assertFalse(authorizer.canJoin("88888", "2002"));
    }

    @Test
    void groupServiceFailureFailsClosed() {
        // 群成员服务异常：fail-closed 拒绝，绝不放行
        when(groupMemberService.queryOne(anyLong(), anyLong())).thenThrow(new RuntimeException("dubbo down"));
        assertFalse(authorizer.canJoin("88888", "1001"));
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
        assertFalse(authorizer.canJoin("p2p-1001-2002", null));
        assertFalse(authorizer.canJoin("p2p-1001-2002", "  "));
        assertFalse(authorizer.canJoin("  ", "1001"));
    }
}
