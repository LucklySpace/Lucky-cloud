package com.xy.lucky.business.service.impl;

import com.xy.lucky.business.common.LeafIdGenerator;
import com.xy.lucky.business.common.LockExecutor;
import com.xy.lucky.business.config.IdGeneratorConstant;
import com.xy.lucky.business.domain.dto.GroupDto;
import com.xy.lucky.business.domain.dto.GroupInviteDto;
import com.xy.lucky.business.domain.mapper.GroupInviteBeanMapper;
import com.xy.lucky.business.domain.mapper.GroupMemberBeanMapper;
import com.xy.lucky.business.service.GroupViewAssembler;
import com.xy.lucky.business.service.MuteService;
import com.xy.lucky.core.enums.IMessageContentType;
import com.xy.lucky.domain.po.ImGroupInviteRequestPo;
import com.xy.lucky.domain.po.ImGroupMemberPo;
import com.xy.lucky.domain.po.ImGroupPo;
import com.xy.lucky.domain.po.ImUserDataPo;
import com.xy.lucky.rpc.api.database.group.ImGroupDubboService;
import com.xy.lucky.rpc.api.database.group.ImGroupExtDubboService;
import com.xy.lucky.rpc.api.database.group.ImGroupInviteRequestDubboService;
import com.xy.lucky.rpc.api.database.group.ImGroupMemberDubboService;
import com.xy.lucky.rpc.api.database.group.ImGroupNoticeDubboService;
import com.xy.lucky.rpc.api.database.user.ImUserDataDubboService;
import com.xy.lucky.rpc.api.message.MessageDubboService;
import com.xy.lucky.rpc.api.oss.media.MediaDubboService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GroupServiceImplTest {

    @Mock
    private LeafIdGenerator leafIdGenerator;
    @Mock
    private LockExecutor lockExecutor;
    @Mock
    private MuteService muteService;
    @Mock
    private GroupViewAssembler groupViewAssembler;
    @Mock
    private GroupMemberBeanMapper groupMemberBeanMapper;
    @Mock
    private GroupInviteBeanMapper groupInviteBeanMapper;
    @Mock
    private ImUserDataDubboService userDataDubboService;
    @Mock
    private ImGroupDubboService groupDubboService;
    @Mock
    private ImGroupMemberDubboService groupMemberDubboService;
    @Mock
    private ImGroupInviteRequestDubboService groupInviteRequestDubboService;
    @Mock
    private ImGroupExtDubboService groupExtDubboService;
    @Mock
    private ImGroupNoticeDubboService groupNoticeDubboService;
    @Mock
    private MediaDubboService mediaDubboService;
    @Mock
    private MessageDubboService messageDubboService;

    private GroupServiceImpl groupService;

    @BeforeEach
    void setUp() {
        groupService = new GroupServiceImpl(
                leafIdGenerator,
                lockExecutor,
                muteService,
                groupViewAssembler,
                groupMemberBeanMapper,
                groupInviteBeanMapper
        );
        ReflectionTestUtils.setField(groupService, "userDataDubboService", userDataDubboService);
        ReflectionTestUtils.setField(groupService, "groupDubboService", groupDubboService);
        ReflectionTestUtils.setField(groupService, "groupMemberDubboService", groupMemberDubboService);
        ReflectionTestUtils.setField(groupService, "groupInviteRequestDubboService", groupInviteRequestDubboService);
        ReflectionTestUtils.setField(groupService, "groupExtDubboService", groupExtDubboService);
        ReflectionTestUtils.setField(groupService, "groupNoticeDubboService", groupNoticeDubboService);
        ReflectionTestUtils.setField(groupService, "mediaDubboService", mediaDubboService);
        ReflectionTestUtils.setField(groupService, "messageDubboService", messageDubboService);

        doAnswer(invocation -> {
            Supplier<?> supplier = invocation.getArgument(1);
            return supplier.get();
        }).when(lockExecutor).execute(anyString(), any(Supplier.class));
    }

    @Test
    void inviteGroupShouldUseLeafKeysWhenCreatingGroup() {
        GroupInviteDto dto = new GroupInviteDto()
                .setUserId(1L)
                .setType(IMessageContentType.CREATE_GROUP.getCode())
                .setMemberIds(List.of(2L));

        when(leafIdGenerator.nextLong(IdGeneratorConstant.group_id)).thenReturn(1000L);
        when(leafIdGenerator.nextLong(IdGeneratorConstant.group_member_id)).thenReturn(2001L, 2002L);
        when(leafIdGenerator.nextLong(IdGeneratorConstant.group_member_sort_id)).thenReturn(3001L, 3002L);
        when(groupDubboService.create(any(ImGroupPo.class))).thenReturn(true);
        when(groupExtDubboService.create(any())).thenReturn(true);
        when(groupMemberDubboService.createBatch(any())).thenReturn(true);
        when(groupMemberDubboService.countByGroupId(1000L)).thenReturn(2L);
        when(groupDubboService.modify(any(ImGroupPo.class))).thenReturn(true);
        when(groupMemberDubboService.queryList(1000L)).thenReturn(List.of());

        String result = groupService.inviteGroup(dto);

        assertEquals("1000", result);
        verify(leafIdGenerator).nextLong(IdGeneratorConstant.group_id);
        verify(leafIdGenerator, times(2)).nextLong(IdGeneratorConstant.group_member_id);
        verify(leafIdGenerator, times(2)).nextLong(IdGeneratorConstant.group_member_sort_id);

        ArgumentCaptor<List<ImGroupMemberPo>> memberCaptor = ArgumentCaptor.forClass(List.class);
        verify(groupMemberDubboService).createBatch(memberCaptor.capture());
        assertEquals(2, memberCaptor.getValue().size());
        assertEquals(2001L, memberCaptor.getValue().get(0).getId());
        assertEquals(3001L, memberCaptor.getValue().get(0).getMemberSort());
        assertEquals(2002L, memberCaptor.getValue().get(1).getId());
        assertEquals(3002L, memberCaptor.getValue().get(1).getMemberSort());
    }

    @Test
    void inviteGroupShouldUseLeafKeysWhenCreatingInviteRequests() {
        GroupInviteDto dto = new GroupInviteDto()
                .setGroupId(1000L)
                .setUserId(1L)
                .setType(IMessageContentType.INVITE_TO_GROUP.getCode())
                .setMessage("join")
                .setMemberIds(List.of(2L));

        when(groupMemberDubboService.queryList(1000L)).thenReturn(List.of(
                new ImGroupMemberPo().setUserId(1L)
        ));
        when(groupDubboService.queryOne(1000L)).thenReturn(new ImGroupPo().setGroupId(1000L).setOwnerId(1L).setGroupName("g1"));
        when(groupInviteBeanMapper.toPendingInviteRequestInternal(eq(1000L), eq(2L), eq("join"), eq(1L), any()))
                .thenReturn(new ImGroupInviteRequestPo()
                        .setGroupId(1000L)
                        .setApplyUserId(2L)
                        .setOperatorId(1L));
        when(leafIdGenerator.nextLong(IdGeneratorConstant.group_invite_id)).thenReturn(7001L, 7002L);
        when(leafIdGenerator.nextString(IdGeneratorConstant.private_message_id)).thenReturn("temp-invite");
        when(groupInviteRequestDubboService.createBatch(any())).thenReturn(true);
        when(userDataDubboService.queryOne(1L)).thenReturn(new ImUserDataPo().setUserId(1L).setNickname("u1"));

        String result = groupService.inviteGroup(dto);

        assertEquals("1000", result);
        verify(leafIdGenerator, times(2)).nextLong(IdGeneratorConstant.group_invite_id);

        ArgumentCaptor<List<ImGroupInviteRequestPo>> requestCaptor = ArgumentCaptor.forClass(List.class);
        verify(groupInviteRequestDubboService).createBatch(requestCaptor.capture());
        assertEquals(1, requestCaptor.getValue().size());
        assertEquals(7001L, requestCaptor.getValue().get(0).getId());
        assertEquals(7002L, requestCaptor.getValue().get(0).getApplyId());
        verify(leafIdGenerator).nextString(IdGeneratorConstant.private_message_id);
    }

    @Test
    void setAnnouncementShouldUseLeafKeyWhenCreatingTopNotice() {
        GroupDto dto = new GroupDto()
                .setGroupId(1000L)
                .setUserId(1L)
                .setNotification("公告内容");

        when(groupMemberDubboService.queryOne(1000L, 1L)).thenReturn(new ImGroupMemberPo()
                .setGroupRole((short) 1)
                .setMemberStatus((short) 1));
        when(groupDubboService.queryOne(1000L)).thenReturn(new ImGroupPo()
                .setGroupId(1000L)
                .setGroupName("g1")
                .setNoticeVersion(0L));
        when(groupNoticeDubboService.queryTopOne(1000L)).thenReturn(null);
        when(leafIdGenerator.nextLong(IdGeneratorConstant.group_notice_id)).thenReturn(8001L);
        when(groupNoticeDubboService.create(any())).thenReturn(true);
        when(groupDubboService.modify(any(ImGroupPo.class))).thenReturn(true);
        when(userDataDubboService.queryOne(1L)).thenReturn(new ImUserDataPo().setUserId(1L).setNickname("owner"));

        groupService.setAnnouncement(dto);

        verify(leafIdGenerator).nextLong(IdGeneratorConstant.group_notice_id);
        ArgumentCaptor<com.xy.lucky.domain.po.ImGroupNoticePo> noticeCaptor =
                ArgumentCaptor.forClass(com.xy.lucky.domain.po.ImGroupNoticePo.class);
        verify(groupNoticeDubboService).create(noticeCaptor.capture());
        assertNotNull(noticeCaptor.getValue());
        assertEquals(8001L, noticeCaptor.getValue().getId());
        assertEquals("公告内容", noticeCaptor.getValue().getGroupNotice());
        verify(messageDubboService).sendGroupAction(any());
    }
}
