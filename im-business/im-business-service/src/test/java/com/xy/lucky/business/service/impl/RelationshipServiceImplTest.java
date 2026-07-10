package com.xy.lucky.business.service.impl;

import com.xy.lucky.business.api.dto.relationship.FriendAddDto;
import com.xy.lucky.business.api.dto.relationship.FriendApproveDto;
import com.xy.lucky.business.api.dto.relationship.FriendDeleteDto;
import com.xy.lucky.business.api.dto.relationship.FriendRemarkUpdateDto;
import com.xy.lucky.business.common.LockExecutor;
import com.xy.lucky.business.config.BusinessRpcClients;
import com.xy.lucky.business.domain.mapper.RelationshipMapper;
import com.xy.lucky.business.domain.mapper.UserMapper;
import com.xy.lucky.business.exception.MessageException;
import com.xy.lucky.business.repository.friendship.FriendshipRelationRepository;
import com.xy.lucky.business.notification.NotificationCenter;
import com.xy.lucky.business.notification.NotificationEventType;
import com.xy.lucky.business.service.FriendAliasService;
import com.xy.lucky.business.service.GroupViewAssembler;
import com.xy.lucky.domain.po.ImFriendshipPo;
import com.xy.lucky.domain.po.ImFriendshipRequestPo;
import com.xy.lucky.rpc.api.leaf.ImBizIdDubboService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.quality.Strictness;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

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
    private FriendAliasService friendAliasService;
    @Mock
    private NotificationCenter notificationCenter;
    @Mock
    private ImBizIdDubboService bizIdService;
    @Mock
    private BusinessRpcClients businessRpcClients;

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
                friendAliasService,
                notificationCenter,
                businessRpcClients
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

        relationshipService.approveFriend(request);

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

        assertThrows(MessageException.class, () -> relationshipService.approveFriend(request));
    }

    @Test
    void approveFriendShouldRejectProcessedRequest() {
        FriendApproveDto request = new FriendApproveDto();
        request.setId(11L);
        request.setApproveStatus(1);
        when(friendshipRelationRepository.findFriendshipRequestByApplyId(11L)).thenReturn(new ImFriendshipRequestPo()
                .setApplyId(11L)
                .setApplyStatus((short) 1));

        assertThrows(MessageException.class, () -> relationshipService.approveFriend(request));
        verify(friendshipRelationRepository, never()).createFriendship(any());
    }

    @Test
    void updateFriendRemarkShouldPersistAliasForFriend() {
        FriendRemarkUpdateDto request = new FriendRemarkUpdateDto();
        request.setFromId(1L);
        request.setToId(2L);
        request.setRemark("同事");
        when(friendshipRelationRepository.findFriendship(1L, 2L)).thenReturn(new ImFriendshipPo());

        assertTrue(relationshipService.updateFriendRemark(request).isSuccess());
        verify(friendAliasService).saveAlias(1L, 2L, "同事");
    }

    @Test
    void delFriendShouldRemoveAlias() {
        FriendDeleteDto request = new FriendDeleteDto();
        request.setFromId(1L);
        request.setToId(2L);
        relationshipService.delFriend(request);
        verify(friendAliasService).removeAlias(1L, 2L);
        verify(notificationCenter, times(2)).notify(anyString(), argThat(e ->
                e.type() == NotificationEventType.FRIEND_RELATION_REMOVED
                        && "friendship".equals(e.entityType())));
    }
}
