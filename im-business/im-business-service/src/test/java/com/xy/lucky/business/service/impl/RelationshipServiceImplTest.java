package com.xy.lucky.business.service.impl;

import com.xy.lucky.business.api.dto.relationship.*;
import com.xy.lucky.business.common.LockExecutor;
import com.xy.lucky.business.config.BusinessRpcClients;
import com.xy.lucky.business.domain.mapper.RelationshipMapper;
import com.xy.lucky.business.domain.mapper.UserMapper;
import com.xy.lucky.business.exception.MessageException;
import com.xy.lucky.business.notification.NotificationCenter;
import com.xy.lucky.business.notification.NotificationEventType;
import com.xy.lucky.business.repository.friendship.FriendshipRelationRepository;
import com.xy.lucky.business.risk.BusinessRiskGuard;
import com.xy.lucky.business.service.GroupViewAssembler;
import com.xy.lucky.core.enums.IMBlackSource;
import com.xy.lucky.domain.po.ImFriendBlacklistPo;
import com.xy.lucky.domain.po.ImFriendshipPo;
import com.xy.lucky.domain.po.ImFriendshipRequestPo;
import com.xy.lucky.domain.po.ImUserDataPo;
import com.xy.lucky.rpc.api.leaf.ImBizIdDubboService;
import org.apache.dubbo.rpc.RpcException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.mockito.Mockito.anyLong;
import static org.mockito.Mockito.anyShort;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class RelationshipServiceImplTest {

    @Mock
    private LockExecutor lockExecutor;
    @Mock
    private UserMapper userMapper;
    @Mock
    private RelationshipMapper relationshipMapper;
    @Mock
    private GroupViewAssembler groupViewAssembler;
    @Mock
    private FriendshipRelationRepository friendshipRelationRepository;
    @Mock
    private NotificationCenter notificationCenter;
    @Mock
    private ImBizIdDubboService bizIdService;
    @Mock
    private BusinessRpcClients businessRpcClients;
    @Mock
    private BusinessRiskGuard businessRiskGuard;

    private RelationshipServiceImpl relationshipService;

    @BeforeEach
    void setUp() {
        when(businessRpcClients.getBizIdService()).thenReturn(bizIdService);
        relationshipService = new RelationshipServiceImpl(
                lockExecutor,
                userMapper,
                relationshipMapper,
                groupViewAssembler,
                friendshipRelationRepository,
                notificationCenter,
                businessRpcClients,
                businessRiskGuard
        );

        doAnswer(invocation -> {
            Supplier<?> supplier = invocation.getArgument(1);
            return supplier.get();
        }).when(lockExecutor).execute(anyString(), any(Supplier.class));
        doAnswer(invocation -> {
            Runnable runnable = invocation.getArgument(1);
            runnable.run();
            return null;
        }).when(lockExecutor).execute(anyString(), any(Runnable.class));
    }

    @Test
    void addFriendShouldUseTypedApplyAndRequestIds() {
        FriendAddDto request = new FriendAddDto();
        request.setFromId(1L);
        request.setToId(2L);
        request.setMessage("hello");

        when(friendshipRelationRepository.findUserData(2L)).thenReturn(new com.xy.lucky.domain.po.ImUserDataPo().setUserId(2L));
        when(friendshipRelationRepository.findFriendship(1L, 2L)).thenReturn(null);
        when(friendshipRelationRepository.findPendingFriendRequest(1L, 2L)).thenReturn(null);
        when(friendshipRelationRepository.findPendingFriendRequest(2L, 1L)).thenReturn(null);
        when(bizIdService.nextFriendApplyId()).thenReturn(11L);
        when(bizIdService.nextFriendshipRequestId()).thenReturn(22L);
        when(relationshipMapper.toNewFriendRequestPo(request)).thenReturn(new ImFriendshipRequestPo());
        when(friendshipRelationRepository.createFriendshipRequest(any(ImFriendshipRequestPo.class))).thenReturn(true);

        assertEquals("11", relationshipService.addFriend(request));
        verify(bizIdService).nextFriendApplyId();
        verify(bizIdService).nextFriendshipRequestId();

        ArgumentCaptor<ImFriendshipRequestPo> requestCaptor = ArgumentCaptor.forClass(ImFriendshipRequestPo.class);
        verify(friendshipRelationRepository).createFriendshipRequest(requestCaptor.capture());
        assertEquals(22L, requestCaptor.getValue().getId());
        assertEquals(11L, requestCaptor.getValue().getApplyId());
        verify(notificationCenter).notify(eq("2"), argThat(e ->
                e.type() == NotificationEventType.FRIEND_REQUEST_CREATED
                        && "11".equals(e.requestId())
                        && "friend_request".equals(e.entityType())
                        && "11".equals(e.entityId())
                        && "1".equals(e.actorId())
                        && "2".equals(e.targetId())));
    }

    @Test
    void addFriendShouldRejectSelfAdd() {
        FriendAddDto request = new FriendAddDto();
        request.setFromId(1L);
        request.setToId(1L);
        assertThrows(MessageException.class, () -> relationshipService.addFriend(request));
    }

    @Test
    void approveFriendShouldUseTypedFriendshipIds() {
        FriendApproveDto request = new FriendApproveDto();
        request.setId(11L);
        request.setApproveStatus(1);

        when(friendshipRelationRepository.findFriendshipRequestByApplyId(11L)).thenReturn(new ImFriendshipRequestPo()
                .setApplyId(11L)
                .setUserId(1L)
                .setTargetId(2L)
                .setApplyStatus((short) 0)
                .setExpireTime(LocalDateTime.now(ZoneOffset.UTC).plusDays(1)));
        when(friendshipRelationRepository.findFriendship(1L, 2L)).thenReturn(null);
        when(bizIdService.nextFriendshipId()).thenReturn(101L, 102L);
        when(friendshipRelationRepository.createFriendship(any(ImFriendshipPo.class))).thenReturn(true);
        when(friendshipRelationRepository.modifyFriendshipRequestStatus(11L, (short) 1)).thenReturn(true);

        relationshipService.approveFriend(request, 2L); // 审批者=收件人 targetId=2

        verify(bizIdService, times(2)).nextFriendshipId();
        verify(friendshipRelationRepository, times(2)).createFriendship(any(ImFriendshipPo.class));
        verify(friendshipRelationRepository).modifyFriendshipRequestStatus(11L, (short) 1);
        verify(notificationCenter).notify(eq("1"), argThat(e ->
                e.type() == NotificationEventType.FRIEND_REQUEST_HANDLED
                        && "11".equals(e.requestId())
                        && "friend_request".equals(e.entityType())
                        && "2".equals(e.actorId())
                        && "1".equals(e.targetId())));
    }

    @Test
    void approveFriendShouldFailWhenRequestStatusUpdateFails() {
        FriendApproveDto request = new FriendApproveDto();
        request.setId(11L);
        request.setApproveStatus(1);

        when(friendshipRelationRepository.findFriendshipRequestByApplyId(11L)).thenReturn(new ImFriendshipRequestPo()
                .setApplyId(11L)
                .setUserId(1L)
                .setTargetId(2L)
                .setApplyStatus((short) 0)
                .setExpireTime(LocalDateTime.now(ZoneOffset.UTC).plusDays(1)));
        when(friendshipRelationRepository.findFriendship(1L, 2L)).thenReturn(new ImFriendshipPo());
        when(friendshipRelationRepository.modifyFriendshipRequestStatus(11L, (short) 1)).thenReturn(false);

        assertThrows(MessageException.class, () -> relationshipService.approveFriend(request, 2L));
    }

    @Test
    void approveFriendShouldRejectProcessedRequest() {
        FriendApproveDto request = new FriendApproveDto();
        request.setId(11L);
        request.setApproveStatus(1);
        when(friendshipRelationRepository.findFriendshipRequestByApplyId(11L)).thenReturn(new ImFriendshipRequestPo()
                .setApplyId(11L)
                .setTargetId(2L)
                .setApplyStatus((short) 1));

        assertThrows(MessageException.class, () -> relationshipService.approveFriend(request, 2L));
        verify(friendshipRelationRepository, never()).createFriendship(any());
    }

    @Test
    void approveFriendRejectsNonRecipient() {
        // 越权：审批者非该请求收件人(targetId=2)，须拒绝且不建立好友/不改状态
        FriendApproveDto request = new FriendApproveDto();
        request.setId(11L);
        request.setApproveStatus(1);
        when(friendshipRelationRepository.findFriendshipRequestByApplyId(11L)).thenReturn(new ImFriendshipRequestPo()
                .setApplyId(11L)
                .setUserId(1L)
                .setTargetId(2L)
                .setApplyStatus((short) 0)
                .setExpireTime(LocalDateTime.now(ZoneOffset.UTC).plusDays(1)));

        assertThrows(MessageException.class, () -> relationshipService.approveFriend(request, 999L));
        verify(friendshipRelationRepository, never()).createFriendship(any());
        verify(friendshipRelationRepository, never()).modifyFriendshipRequestStatus(anyLong(), anyShort());
    }

    /** 备注必须落到关系行上（而非只写缓存），否则 Redis 一丢用户备注就没了。 */
    @Test
    void updateFriendRemarkShouldPersistRemarkForFriend() {
        FriendRemarkUpdateDto request = new FriendRemarkUpdateDto();
        request.setFromId(1L);
        request.setToId(2L);
        request.setRemark("同事");
        when(friendshipRelationRepository.findFriendship(1L, 2L)).thenReturn(new ImFriendshipPo());
        when(friendshipRelationRepository.updateFriendRemark(1L, 2L, "同事")).thenReturn(true);

        assertTrue(relationshipService.updateFriendRemark(request).isSuccess());
        verify(friendshipRelationRepository).updateFriendRemark(1L, 2L, "同事");
    }

    /** 传空白 = 清空备注：必须落库为 null，不能被当作「没传」而静默忽略。 */
    @Test
    void updateFriendRemarkShouldClearRemarkWhenBlank() {
        FriendRemarkUpdateDto request = new FriendRemarkUpdateDto();
        request.setFromId(1L);
        request.setToId(2L);
        request.setRemark("   ");
        when(friendshipRelationRepository.findFriendship(1L, 2L)).thenReturn(new ImFriendshipPo());
        when(friendshipRelationRepository.updateFriendRemark(1L, 2L, null)).thenReturn(true);

        assertTrue(relationshipService.updateFriendRemark(request).isSuccess());
        verify(friendshipRelationRepository).updateFriendRemark(1L, 2L, null);
    }

    /** 备注私有：只广播给本人多端，绝不能通知被备注的一方。 */
    @Test
    void updateFriendRemarkShouldNotifyOwnerOnly() {
        FriendRemarkUpdateDto request = new FriendRemarkUpdateDto();
        request.setFromId(1L);
        request.setToId(2L);
        request.setRemark("同事");
        when(friendshipRelationRepository.findFriendship(1L, 2L)).thenReturn(new ImFriendshipPo());
        when(friendshipRelationRepository.updateFriendRemark(any(), any(), any())).thenReturn(true);

        relationshipService.updateFriendRemark(request);

        verify(notificationCenter, times(1)).notify(eq("1"), argThat(e ->
                e.type() == NotificationEventType.FRIEND_REMARK_UPDATED));
        // 被备注方（2）不应收到任何通知
        verify(notificationCenter, never()).notify(eq("2"), any());
    }

    /** 非好友不能设备注，且不得写库。 */
    @Test
    void updateFriendRemarkShouldRejectNonFriend() {
        FriendRemarkUpdateDto request = new FriendRemarkUpdateDto();
        request.setFromId(1L);
        request.setToId(2L);
        request.setRemark("同事");
        when(friendshipRelationRepository.findFriendship(1L, 2L)).thenReturn(null);

        assertThrows(MessageException.class, () -> relationshipService.updateFriendRemark(request));
        verify(friendshipRelationRepository, never()).updateFriendRemark(any(), any(), any());
    }

    @Test
    void delFriendShouldRemoveBothDirections() {
        FriendDeleteDto request = new FriendDeleteDto();
        request.setFromId(1L);
        request.setToId(2L);
        relationshipService.delFriend(request);
        // 备注随关系行软删一起失效，无需再单独清缓存
        verify(friendshipRelationRepository).removeFriendship(1L, 2L);
        verify(friendshipRelationRepository).removeFriendship(2L, 1L);
        verify(notificationCenter, times(2)).notify(anyString(), argThat(e ->
                e.type() == NotificationEventType.FRIEND_RELATION_REMOVED
                        && "friendship".equals(e.entityType())));
    }

    // ==================== 黑名单 ====================

    /** 拉黑是**单向**的：只写一条 (1→2)。若像删好友那样写双向，等于把对方也拉黑了。 */
    @Test
    void blockFriendShouldCreateSingleDirectionalRecord() {
        when(bizIdService.nextFriendshipId()).thenReturn(100L);
        when(friendshipRelationRepository.findBlacklist(1L, 2L)).thenReturn(null);
        when(friendshipRelationRepository.createBlacklist(any())).thenReturn(true);

        FriendBlockDto request = new FriendBlockDto();
        request.setFromId(1L);
        request.setToId(2L);
        request.setReason("骚扰");

        assertTrue(relationshipService.blockFriend(request).isSuccess());

        ArgumentCaptor<ImFriendBlacklistPo> captor = ArgumentCaptor.forClass(ImFriendBlacklistPo.class);
        verify(friendshipRelationRepository, times(1)).createBlacklist(captor.capture());
        ImFriendBlacklistPo saved = captor.getValue();
        assertEquals(1L, saved.getUserId());
        assertEquals(2L, saved.getTargetId());
        assertEquals("骚扰", saved.getBlackReason());
        assertEquals(IMBlackSource.MANUAL.getCode(), saved.getBlackSource());
        assertNull(saved.getBlackUntil(), "手动拉黑应为永久，不设截止时间");
    }

    /** 幂等：重复拉黑不应插入第二条。 */
    @Test
    void blockFriendShouldBeIdempotent() {
        when(friendshipRelationRepository.findBlacklist(1L, 2L))
                .thenReturn(new ImFriendBlacklistPo().setUserId(1L).setTargetId(2L));

        FriendBlockDto request = new FriendBlockDto();
        request.setFromId(1L);
        request.setToId(2L);

        assertTrue(relationshipService.blockFriend(request).isSuccess());
        verify(friendshipRelationRepository, never()).createBlacklist(any());
    }

    @Test
    void blockFriendShouldRejectSelf() {
        FriendBlockDto request = new FriendBlockDto();
        request.setFromId(1L);
        request.setToId(1L);
        assertThrows(MessageException.class, () -> relationshipService.blockFriend(request));
    }

    /** 拉黑只通知自己（多端同步），**绝不能通知对方**——对方不应感知被拉黑。 */
    @Test
    void blockFriendShouldNotifyOnlySelf() {
        when(bizIdService.nextFriendshipId()).thenReturn(100L);
        when(friendshipRelationRepository.createBlacklist(any())).thenReturn(true);

        FriendBlockDto request = new FriendBlockDto();
        request.setFromId(1L);
        request.setToId(2L);
        relationshipService.blockFriend(request);

        verify(notificationCenter, times(1)).notify(eq("1"), argThat(e ->
                e.type() == NotificationEventType.FRIEND_BLACKLIST_CHANGED));
        verify(notificationCenter, never()).notify(eq("2"), any());
    }

    @Test
    void unblockFriendShouldRemoveRecord() {
        FriendBlockDto request = new FriendBlockDto();
        request.setFromId(1L);
        request.setToId(2L);

        assertTrue(relationshipService.unblockFriend(request).isSuccess());
        verify(friendshipRelationRepository).removeBlacklist(1L, 2L);
    }

    /** 被拉黑的人必须从联系人列表消失，否则拉黑形同虚设。 */
    @Test
    void contactsShouldExcludeBlockedFriends() {
        when(friendshipRelationRepository.listFriendships(1L, null)).thenReturn(List.of(
                new ImFriendshipPo().setUserId(1L).setFriendId(2L),
                new ImFriendshipPo().setUserId(1L).setFriendId(3L)));
        when(friendshipRelationRepository.listUserDataByIds(any())).thenReturn(List.of(
                new ImUserDataPo().setUserId(2L), new ImUserDataPo().setUserId(3L)));
        // 2 已被拉黑，3 正常
        when(friendshipRelationRepository.listBlockedIds(eq(1L), any())).thenReturn(List.of(2L));

        relationshipService.contacts(1L, null);

        // 只为未被拉黑的 3 组装 VO
        verify(relationshipMapper, times(1)).toFriendProfile(any(), any(), any(), any());
        verify(relationshipMapper).toFriendProfile(
                argThat(rel -> rel != null && Objects.equals(rel.getFriendId(), 3L)),
                any(), any(), any());
    }

    /** 备注直接取自关系行，不再为此多打一次缓存/DB。 */
    @Test
    void contactsShouldTakeRemarkFromRelationRow() {
        when(friendshipRelationRepository.listFriendships(1L, null)).thenReturn(List.of(
                new ImFriendshipPo().setUserId(1L).setFriendId(2L).setRemark("老王")));
        when(friendshipRelationRepository.listUserDataByIds(any()))
                .thenReturn(List.of(new ImUserDataPo().setUserId(2L)));
        when(friendshipRelationRepository.listBlockedIds(eq(1L), any())).thenReturn(List.of());

        relationshipService.contacts(1L, null);

        verify(relationshipMapper).toFriendProfile(any(), eq(1L), eq("老王"), any());
    }

    /** 好友资料页的备注同样来自关系行——判定 isFriend 已经查过这一行，不应再查第二次。 */
    @Test
    void getFriendInfoShouldTakeRemarkFromRelationRow() {
        FriendDetailQueryDto request = new FriendDetailQueryDto();
        request.setFromId(1L);
        request.setToId(2L);
        when(friendshipRelationRepository.findUserData(2L)).thenReturn(new ImUserDataPo().setUserId(2L));
        when(friendshipRelationRepository.findFriendship(1L, 2L))
                .thenReturn(new ImFriendshipPo().setUserId(1L).setFriendId(2L).setRemark("老王"));

        relationshipService.getFriendInfo(request);

        verify(relationshipMapper).toFriendProfile(eq(1L), eq(2L), eq(1), eq("老王"), any());
        verify(friendshipRelationRepository, times(1)).findFriendship(1L, 2L);
    }

    // ==================== 双向好友关系：两向各自判存 / 第二向失败补偿 ====================

    private static ImFriendshipRequestPo pendingRequest() {
        return new ImFriendshipRequestPo()
                .setApplyId(11L)
                .setUserId(1L)
                .setTargetId(2L)
                .setApplyStatus((short) 0)
                .setExpireTime(LocalDateTime.now(ZoneOffset.UTC).plusDays(1));
    }

    /** 上次只成功写了 1→2 一向：重试审批应只补建 2→1，不重复插 1→2。 */
    @Test
    void approveFriendShouldBackfillMissingDirectionOnly() {
        FriendApproveDto request = new FriendApproveDto();
        request.setId(11L);
        request.setApproveStatus(1);
        when(friendshipRelationRepository.findFriendshipRequestByApplyId(11L)).thenReturn(pendingRequest());
        when(friendshipRelationRepository.findFriendship(1L, 2L)).thenReturn(new ImFriendshipPo());
        when(friendshipRelationRepository.findFriendship(2L, 1L)).thenReturn(null);
        when(bizIdService.nextFriendshipId()).thenReturn(102L);
        when(friendshipRelationRepository.createFriendship(any(ImFriendshipPo.class))).thenReturn(true);
        when(friendshipRelationRepository.modifyFriendshipRequestStatus(11L, (short) 1)).thenReturn(true);

        relationshipService.approveFriend(request, 2L);

        ArgumentCaptor<ImFriendshipPo> captor = ArgumentCaptor.forClass(ImFriendshipPo.class);
        verify(friendshipRelationRepository, times(1)).createFriendship(captor.capture());
        assertEquals(2L, captor.getValue().getUserId());
        assertEquals(1L, captor.getValue().getFriendId());
        verify(friendshipRelationRepository, never()).removeFriendship(anyLong(), anyLong());
    }

    /** 两向都在：审批幂等，不再写关系行，只更新申请状态。 */
    @Test
    void approveFriendShouldSkipCreationWhenBothDirectionsExist() {
        FriendApproveDto request = new FriendApproveDto();
        request.setId(11L);
        request.setApproveStatus(1);
        when(friendshipRelationRepository.findFriendshipRequestByApplyId(11L)).thenReturn(pendingRequest());
        when(friendshipRelationRepository.findFriendship(1L, 2L)).thenReturn(new ImFriendshipPo());
        when(friendshipRelationRepository.findFriendship(2L, 1L)).thenReturn(new ImFriendshipPo());
        when(friendshipRelationRepository.modifyFriendshipRequestStatus(11L, (short) 1)).thenReturn(true);

        relationshipService.approveFriend(request, 2L);

        verify(friendshipRelationRepository, never()).createFriendship(any());
        verify(friendshipRelationRepository).modifyFriendshipRequestStatus(11L, (short) 1);
    }

    /** 第二向 RPC 抛异常：补偿删除本次新建的第一向并抛业务异常，不留单向半成品。 */
    @Test
    void approveFriendShouldCompensateFirstDirectionWhenSecondInsertThrowsRpcException() {
        FriendApproveDto request = new FriendApproveDto();
        request.setId(11L);
        request.setApproveStatus(1);
        when(friendshipRelationRepository.findFriendshipRequestByApplyId(11L)).thenReturn(pendingRequest());
        when(friendshipRelationRepository.findFriendship(anyLong(), anyLong())).thenReturn(null);
        when(bizIdService.nextFriendshipId()).thenReturn(101L, 102L);
        when(friendshipRelationRepository.createFriendship(any(ImFriendshipPo.class)))
                .thenReturn(true)
                .thenThrow(new RpcException(RpcException.TIMEOUT_EXCEPTION, "timeout"));

        assertThrows(MessageException.class, () -> relationshipService.approveFriend(request, 2L));

        verify(friendshipRelationRepository).removeFriendship(1L, 2L);
        verify(friendshipRelationRepository, never()).modifyFriendshipRequestStatus(anyLong(), anyShort());
    }

    /** 第一向本就存在、第二向失败：不得误删那条已存在的第一向。 */
    @Test
    void approveFriendShouldNotRemovePreexistingDirectionWhenSecondInsertFails() {
        FriendApproveDto request = new FriendApproveDto();
        request.setId(11L);
        request.setApproveStatus(1);
        when(friendshipRelationRepository.findFriendshipRequestByApplyId(11L)).thenReturn(pendingRequest());
        when(friendshipRelationRepository.findFriendship(1L, 2L)).thenReturn(new ImFriendshipPo());
        when(friendshipRelationRepository.findFriendship(2L, 1L)).thenReturn(null);
        when(bizIdService.nextFriendshipId()).thenReturn(102L);
        when(friendshipRelationRepository.createFriendship(any(ImFriendshipPo.class))).thenReturn(false);

        assertThrows(MessageException.class, () -> relationshipService.approveFriend(request, 2L));

        verify(friendshipRelationRepository, never()).removeFriendship(anyLong(), anyLong());
    }
}
