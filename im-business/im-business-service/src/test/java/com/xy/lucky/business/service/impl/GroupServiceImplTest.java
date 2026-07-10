package com.xy.lucky.business.service.impl;

import com.xy.lucky.business.api.dto.group.GroupDto;
import com.xy.lucky.business.api.dto.group.GroupCreateDto;
import com.xy.lucky.business.api.dto.group.GroupInviteMembersDto;
import com.xy.lucky.business.api.vo.group.GroupTextResultVo;
import com.xy.lucky.business.common.LockExecutor;
import com.xy.lucky.business.config.BusinessRpcClients;
import com.xy.lucky.business.domain.mapper.GroupMapper;
import com.xy.lucky.core.enums.IMApproveStatus;
import com.xy.lucky.core.enums.IMessageContentType;
import com.xy.lucky.business.repository.group.GroupDomainRepository;
import com.xy.lucky.business.notification.NotificationCenter;
import com.xy.lucky.business.notification.NotificationEventType;
import com.xy.lucky.business.service.GroupViewAssembler;
import com.xy.lucky.business.service.MuteService;
import com.xy.lucky.core.model.IMGroupAction;
import com.xy.lucky.core.model.IMGroupMessage;
import com.xy.lucky.core.model.IMSingleMessage;
import com.xy.lucky.core.model.IMessage;
import com.xy.lucky.domain.po.ImGroupExtPo;
import com.xy.lucky.domain.po.ImGroupInviteRequestPo;
import com.xy.lucky.domain.po.ImGroupPo;
import com.xy.lucky.domain.po.ImGroupMemberPo;
import com.xy.lucky.rpc.api.leaf.ImBizIdDubboService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.quality.Strictness;

import java.util.Map;
import java.util.List;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class GroupServiceImplTest {

    @Mock
    private ImBizIdDubboService bizIdService;
    @Mock
    private BusinessRpcClients businessRpcClients;
    @Mock
    private GroupDomainRepository groupDomainRepository;
    @Mock
    private LockExecutor lockExecutor;
    @Mock
    private MuteService muteService;
    @Mock
    private NotificationCenter notificationCenter;
    @Mock
    private GroupViewAssembler groupViewAssembler;
    @Mock
    private GroupMapper groupMapper;

    private GroupServiceImpl groupService;

    @BeforeEach
    void setUp() {
        when(businessRpcClients.getBizIdService()).thenReturn(bizIdService);
        groupService = new GroupServiceImpl(
                groupDomainRepository,
                businessRpcClients,
                lockExecutor,
                muteService,
                notificationCenter,
                groupViewAssembler,
                groupMapper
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
    void createGroupShouldUseTypedBizIds() {
        GroupCreateDto request = new GroupCreateDto();
        request.setUserId(1L);
        request.setMemberIds(List.of(1L, 2L, 2L, 3L));

        when(bizIdService.nextGroupId()).thenReturn(1000L);
        when(groupDomainRepository.createGroup(any())).thenReturn(true);
        when(groupDomainRepository.createGroupExt(any())).thenReturn(true);
        when(bizIdService.nextGroupMemberId()).thenReturn(2000L, 2001L, 2002L);
        when(bizIdService.nextGroupMemberSortId()).thenReturn(1L, 2L, 3L);
        when(groupDomainRepository.createGroupMembersBatch(any())).thenReturn(true);
        when(groupDomainRepository.countGroupMembers(1000L)).thenReturn(3L);
        when(groupDomainRepository.modifyGroup(any())).thenReturn(true);
        when(groupMapper.toTextResult("1000")).thenReturn(new GroupTextResultVo("1000"));

        GroupTextResultVo result = groupService.createGroup(request);
        assertEquals("1000", result.getValue());
        verify(bizIdService, times(1)).nextGroupId();
        verify(groupDomainRepository).createGroupMembersBatch(argThat(members -> {
            List<ImGroupMemberPo> list = (List<ImGroupMemberPo>) members;
            return list.size() == 3
                    && list.stream().map(ImGroupMemberPo::getUserId).toList().equals(List.of(1L, 2L, 3L));
        }));
        ArgumentCaptor<IMGroupMessage> messageCaptor = ArgumentCaptor.forClass(IMGroupMessage.class);
        verify(groupDomainRepository).sendGroupMessage(messageCaptor.capture());
        assertThat(messageCaptor.getValue().getFromId()).isEqualTo("1");
    }

    @Test
    void inviteMembersShouldCreatePendingRequestsWhenGroupRequiresApproval() {
        GroupInviteMembersDto request = new GroupInviteMembersDto()
                .setGroupId(10L)
                .setUserId(1L)
                .setMemberIds(List.of(2L, 2L, 3L))
                .setMessage("join us");
        ImGroupPo group = new ImGroupPo().setGroupId(10L).setOwnerId(9L).setGroupName("team");
        ImGroupMemberPo inviter = new ImGroupMemberPo()
                .setGroupId(10L)
                .setUserId(1L)
                .setGroupRole((short) 0)
                .setMemberStatus((short) 1);

        when(groupDomainRepository.queryGroup(10L)).thenReturn(group);
        when(groupDomainRepository.queryGroupExt(10L)).thenReturn(new ImGroupExtPo().setGroupId(10L).setJoinType((short) 2));
        when(groupDomainRepository.listGroupMembers(10L)).thenReturn(List.of(inviter));
        when(groupDomainRepository.listInviteRequests(10L, IMApproveStatus.PENDING.getCode().shortValue())).thenReturn(List.of());
        when(bizIdService.nextGroupInviteId()).thenReturn(100L, 101L, 102L, 103L);
        when(groupMapper.toPendingInviteRequest(eq(10L), anyLong(), eq("join us"), eq(9L), any()))
                .thenAnswer(invocation -> new ImGroupInviteRequestPo()
                        .setGroupId(invocation.getArgument(0))
                        .setApplyUserId(invocation.getArgument(1))
                        .setApplyReason(invocation.getArgument(2))
                        .setOperatorId(invocation.getArgument(3))
                        .setInviteStatus(IMApproveStatus.PENDING.getCode().shortValue())
                        .setExpireTime(invocation.getArgument(4)));
        when(groupDomainRepository.createInviteRequestsBatch(any())).thenReturn(true);
        when(groupMapper.toTextResult("10")).thenReturn(new GroupTextResultVo("10"));

        GroupTextResultVo result = groupService.inviteMembersToGroup(request);

        assertThat(result.getValue()).isEqualTo("10");
        verify(groupDomainRepository).createInviteRequestsBatch(argThat(requests -> {
            List<ImGroupInviteRequestPo> list = (List<ImGroupInviteRequestPo>) requests;
            return list.size() == 2
                    && list.stream().map(ImGroupInviteRequestPo::getApplyUserId).toList().equals(List.of(2L, 3L));
        }));
        // 单轨：每个被邀请人收到一条 401 INVITE_TO_GROUP 单聊消息（驱动客户端邀请气泡），不再发 903 业务通知
        ArgumentCaptor<IMSingleMessage> inviteCaptor = ArgumentCaptor.forClass(IMSingleMessage.class);
        verify(groupDomainRepository, times(2)).sendSingleMessage(inviteCaptor.capture());
        assertThat(inviteCaptor.getAllValues()).allSatisfy(msg -> {
            assertThat(msg.getMessageContentType()).isEqualTo(IMessageContentType.INVITE_TO_GROUP.getCode());
            assertThat(msg.getFromId()).isEqualTo("1");
            IMessage.GroupInviteMessageBody body = (IMessage.GroupInviteMessageBody) msg.getMessageBody();
            assertThat(body.getGroupId()).isEqualTo("10");
            assertThat(body.getUserId()).isEqualTo(msg.getToId());
            assertThat(body.getApproveStatus()).isEqualTo(IMApproveStatus.PENDING.getCode());
        });
        verify(groupDomainRepository, never()).createGroupMembersBatch(argThat(members -> {
            List<ImGroupMemberPo> list = (List<ImGroupMemberPo>) members;
            return list.stream().anyMatch(member -> List.of(2L, 3L).contains(member.getUserId()));
        }));
    }

    @Test
    void inviteMembersShouldDirectlyAddNewMembersWhenGroupAllowsFreeJoin() {
        GroupInviteMembersDto request = new GroupInviteMembersDto()
                .setGroupId(10L)
                .setUserId(1L)
                .setMemberIds(List.of(1L, 2L, 3L));
        ImGroupPo group = new ImGroupPo().setGroupId(10L).setOwnerId(1L).setGroupName("team");
        ImGroupMemberPo owner = new ImGroupMemberPo()
                .setGroupId(10L)
                .setUserId(1L)
                .setGroupRole((short) 1)
                .setMemberStatus((short) 1);

        when(groupDomainRepository.queryGroup(10L)).thenReturn(group);
        when(groupDomainRepository.queryGroupExt(10L)).thenReturn(new ImGroupExtPo().setGroupId(10L).setJoinType((short) 1));
        when(groupDomainRepository.listGroupMembers(10L)).thenReturn(List.of(owner));
        when(groupDomainRepository.listInviteRequests(10L, IMApproveStatus.PENDING.getCode().shortValue())).thenReturn(List.of());
        when(bizIdService.nextGroupMemberId()).thenReturn(200L, 201L);
        when(bizIdService.nextGroupMemberSortId()).thenReturn(1L, 2L);
        when(groupDomainRepository.createGroupMembersBatch(any())).thenReturn(true);
        when(groupDomainRepository.countGroupMembers(10L)).thenReturn(3L);
        when(groupDomainRepository.modifyGroup(any())).thenReturn(true);
        when(groupMapper.toTextResult("10")).thenReturn(new GroupTextResultVo("10"));

        GroupTextResultVo result = groupService.inviteMembersToGroup(request);

        assertThat(result.getValue()).isEqualTo("10");
        verify(groupDomainRepository).createGroupMembersBatch(argThat(members -> {
            List<ImGroupMemberPo> list = (List<ImGroupMemberPo>) members;
            return list.size() == 2
                    && list.stream().map(ImGroupMemberPo::getUserId).toList().equals(List.of(2L, 3L));
        }));
        verify(groupDomainRepository, never()).createInviteRequestsBatch(any());
        verify(notificationCenter, atLeastOnce()).notifyGroupMembers(
                eq(10L),
                eq(NotificationEventType.GROUP_MEMBERS_ADDED),
                eq(1L),
                any(),
                any()
        );
    }

    @Test
    void setAnnouncementShouldSendGroupOperationOnly() {
        GroupDto request = new GroupDto();
        request.setGroupId(10L);
        request.setUserId(1L);
        request.setNotification("release tonight");

        ImGroupMemberPo owner = new ImGroupMemberPo()
                .setId(1L)
                .setGroupId(10L)
                .setUserId(1L)
                .setGroupRole((short) 1)
                .setMemberStatus((short) 1);
        ImGroupMemberPo member = new ImGroupMemberPo()
                .setId(2L)
                .setGroupId(10L)
                .setUserId(2L)
                .setGroupRole((short) 0)
                .setMemberStatus((short) 1);

        when(groupDomainRepository.findGroupMember(10L, 1L)).thenReturn(owner);
        when(groupDomainRepository.queryGroup(10L)).thenReturn(new ImGroupPo()
                .setGroupId(10L)
                .setGroupName("team")
                .setNoticeVersion(0L));
        when(groupDomainRepository.queryTopGroupNotice(10L)).thenReturn(null);
        when(bizIdService.nextGroupNoticeId()).thenReturn(900L);
        when(groupDomainRepository.createGroupNotice(any())).thenReturn(true);
        when(groupDomainRepository.modifyGroup(any())).thenReturn(true);
        when(groupDomainRepository.findUser(1L)).thenReturn(null);
        when(groupDomainRepository.listGroupMembers(10L)).thenReturn(List.of(owner, member));

        groupService.setAnnouncement(request);

        // 单轨：公告变更仅经可靠的 1005 GROUP_OPERATION 就地下发，携带公告内容；业务通知轨不再广播
        ArgumentCaptor<IMGroupAction> actionCaptor = ArgumentCaptor.forClass(IMGroupAction.class);
        verify(groupDomainRepository).sendGroupAction(actionCaptor.capture());
        IMGroupAction sent = actionCaptor.getValue();
        assertThat(sent.getFromId()).isEqualTo("1");
        assertThat(((IMessage.GroupOperationMessageBody) sent.getMessageBody()).getExtra())
                .containsEntry("announcement", "release tonight");
        verify(notificationCenter, never()).notifyGroupMembers(
                any(), eq(NotificationEventType.GROUP_ANNOUNCEMENT_UPDATED), any(), any(), any());
    }
}
