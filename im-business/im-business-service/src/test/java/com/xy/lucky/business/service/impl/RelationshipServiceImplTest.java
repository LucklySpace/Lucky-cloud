package com.xy.lucky.business.service.impl;

import com.xy.lucky.business.common.LeafIdGenerator;
import com.xy.lucky.business.common.LockExecutor;
import com.xy.lucky.business.config.IdGeneratorConstant;
import com.xy.lucky.business.domain.dto.FriendRequestDto;
import com.xy.lucky.business.domain.mapper.UserDataBeanMapper;
import com.xy.lucky.business.service.GroupViewAssembler;
import com.xy.lucky.domain.po.ImFriendshipPo;
import com.xy.lucky.domain.po.ImFriendshipRequestPo;
import com.xy.lucky.rpc.api.database.friend.ImFriendshipDubboService;
import com.xy.lucky.rpc.api.database.friend.ImFriendshipRequestDubboService;
import com.xy.lucky.rpc.api.database.group.ImGroupDubboService;
import com.xy.lucky.rpc.api.database.user.ImUserDataDubboService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RelationshipServiceImplTest {

    @Mock
    private LockExecutor lockExecutor;
    @Mock
    private UserDataBeanMapper userDataBeanMapper;
    @Mock
    private GroupViewAssembler groupViewAssembler;
    @Mock
    private LeafIdGenerator leafIdGenerator;
    @Mock
    private ImFriendshipDubboService friendshipDubboService;
    @Mock
    private ImFriendshipRequestDubboService friendshipRequestDubboService;
    @Mock
    private ImUserDataDubboService userDataDubboService;
    @Mock
    private ImGroupDubboService groupDubboService;

    private RelationshipServiceImpl relationshipService;

    @BeforeEach
    void setUp() {
        relationshipService = new RelationshipServiceImpl(lockExecutor, userDataBeanMapper, groupViewAssembler, leafIdGenerator);
        ReflectionTestUtils.setField(relationshipService, "friendshipDubboService", friendshipDubboService);
        ReflectionTestUtils.setField(relationshipService, "friendshipRequestDubboService", friendshipRequestDubboService);
        ReflectionTestUtils.setField(relationshipService, "userDataDubboService", userDataDubboService);
        ReflectionTestUtils.setField(relationshipService, "groupDubboService", groupDubboService);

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
    void addFriendShouldUseLeafKeysForApplyAndRequestIds() {
        FriendRequestDto dto = new FriendRequestDto()
                .setFromId(1L)
                .setToId(2L)
                .setMessage("hello");

        when(leafIdGenerator.nextLong(IdGeneratorConstant.friend_apply_id)).thenReturn(11L);
        when(leafIdGenerator.nextLong(IdGeneratorConstant.friendship_request_id)).thenReturn(22L);
        when(friendshipRequestDubboService.create(any(ImFriendshipRequestPo.class))).thenReturn(true);

        String result = relationshipService.addFriend(dto);

        assertEquals("11", result);
        verify(leafIdGenerator).nextLong(IdGeneratorConstant.friend_apply_id);
        verify(leafIdGenerator).nextLong(IdGeneratorConstant.friendship_request_id);

        ArgumentCaptor<ImFriendshipRequestPo> requestCaptor = ArgumentCaptor.forClass(ImFriendshipRequestPo.class);
        verify(friendshipRequestDubboService).create(requestCaptor.capture());
        assertEquals(22L, requestCaptor.getValue().getId());
        assertEquals(11L, requestCaptor.getValue().getApplyId());
    }

    @Test
    void approveFriendShouldUseLeafKeyForBidirectionalFriendshipIds() {
        FriendRequestDto dto = new FriendRequestDto()
                .setId(11L)
                .setApproveStatus(1);

        when(friendshipRequestDubboService.queryOne(11L)).thenReturn(new ImFriendshipRequestPo()
                .setApplyId(11L)
                .setUserId(1L)
                .setTargetId(2L));
        when(leafIdGenerator.nextLong(IdGeneratorConstant.friendship_id)).thenReturn(101L, 102L);

        relationshipService.approveFriend(dto);

        verify(leafIdGenerator, times(2)).nextLong(IdGeneratorConstant.friendship_id);
        verify(friendshipDubboService, times(2)).create(any(ImFriendshipPo.class));
        verify(friendshipRequestDubboService).modifyStatus(11L, (short) 1);
    }
}
