package com.xy.lucky.business.service.impl;

import com.xy.lucky.business.api.dto.group.GroupCreateDto;
import com.xy.lucky.business.api.dto.group.GroupDto;
import com.xy.lucky.business.api.dto.group.GroupInviteDto;
import com.xy.lucky.business.api.dto.group.GroupInviteMembersDto;
import com.xy.lucky.business.api.dto.group.GroupMemberDto;
import com.xy.lucky.business.api.vo.common.BooleanResultVo;
import com.xy.lucky.business.api.vo.group.GroupMemberItemVo;
import com.xy.lucky.business.api.vo.group.GroupTextResultVo;
import com.xy.lucky.business.common.LockExecutor;
import com.xy.lucky.business.config.BusinessRpcClients;
import com.xy.lucky.business.config.SystemRuntimeConfigReader;
import com.xy.lucky.business.domain.mapper.GroupMapper;
import com.xy.lucky.business.exception.GroupException;
import com.xy.lucky.business.notification.NotificationCenter;
import com.xy.lucky.business.notification.NotificationEventType;
import com.xy.lucky.business.repository.friendship.FriendshipRelationRepository;
import com.xy.lucky.business.repository.group.GroupDomainRepository;
import com.xy.lucky.business.risk.BusinessRiskGuard;
import com.xy.lucky.business.service.GroupMemberPolicyEvictor;
import com.xy.lucky.business.service.GroupViewAssembler;
import com.xy.lucky.business.service.MuteService;
import com.xy.lucky.core.enums.IMApproveStatus;
import com.xy.lucky.core.enums.IMessageContentType;
import com.xy.lucky.core.model.IMGroupAction;
import com.xy.lucky.core.model.IMGroupMessage;
import com.xy.lucky.core.model.IMSingleMessage;
import com.xy.lucky.core.model.IMessage;
import com.xy.lucky.domain.po.*;
import com.xy.lucky.rpc.api.leaf.ImBizIdDubboService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.mockito.Mockito.anyLong;
import static org.mockito.Mockito.argThat;
import static org.mockito.Mockito.eq;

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
    @Mock
    private FriendshipRelationRepository friendshipRelationRepository;
    @Mock
    private SystemRuntimeConfigReader systemRuntimeConfigReader;
    @Mock
    private BusinessRiskGuard businessRiskGuard;
    @Mock
    private GroupMemberPolicyEvictor groupMemberPolicyEvictor;

    private GroupServiceImpl groupService;

    @BeforeEach
    void setUp() {
        when(businessRpcClients.getBizIdService()).thenReturn(bizIdService);
        groupService = new GroupServiceImpl(
                groupDomainRepository,
                friendshipRelationRepository,
                businessRpcClients,
                lockExecutor,
                muteService,
                notificationCenter,
                groupViewAssembler,
                groupMapper,
                systemRuntimeConfigReader,
                businessRiskGuard,
                groupMemberPolicyEvictor
        );
        // 无 Redis 运行时覆盖时，读取器应回落到调用方传入的默认值
        when(systemRuntimeConfigReader.getInt(anyString(), anyInt()))
                .thenAnswer(invocation -> invocation.getArgument(1));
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

    // ==================== 群昵称 / 群备注（成员自助修改） ====================

    private void givenNormalMember(long groupId, long userId) {
        when(groupDomainRepository.findGroupMember(groupId, userId)).thenReturn(
                ImGroupMemberPo.builder().groupId(groupId).userId(userId)
                        .memberStatus((short) 1).groupRole((short) 0).build());
        when(groupMapper.toBooleanResult(true)).thenReturn(new BooleanResultVo(true));
    }

    /**
     * 群备注曾被 updateGroupMember 静默丢弃（DTO 收了、库里有列、就是不写），接口还返回成功。
     * 这里钉住：备注必须真的落库。
     */
    @Test
    void updateGroupMemberShouldPersistRemark() {
        givenNormalMember(1000L, 1L);
        when(groupDomainRepository.updateGroupMemberProfile(any(), any(), any(), any())).thenReturn(true);

        GroupMemberDto dto = new GroupMemberDto();
        dto.setGroupId(1000L);
        dto.setUserId(1L);
        dto.setRemark("产品群");

        assertThat(groupService.updateGroupMember(dto).isSuccess()).isTrue();
        verify(groupDomainRepository).updateGroupMemberProfile(1000L, 1L, null, "产品群");
    }

    /** 传空串 = 清空：必须原样透到仓储（由其显式 set 写 NULL），不能被当成「没传」而忽略。 */
    @Test
    void updateGroupMemberShouldPassBlankThroughToClearRemark() {
        givenNormalMember(1000L, 1L);
        when(groupDomainRepository.updateGroupMemberProfile(any(), any(), any(), any())).thenReturn(true);

        GroupMemberDto dto = new GroupMemberDto();
        dto.setGroupId(1000L);
        dto.setUserId(1L);
        dto.setRemark("");

        groupService.updateGroupMember(dto);
        verify(groupDomainRepository).updateGroupMemberProfile(1000L, 1L, null, "");
    }

    /**
     * 群成员列表要带上「我给他起的好友备注」——显示口径 好友备注 > 群昵称 > 用户昵称 的数据来源。
     * 它按<b>请求者</b>回填：换个请求者查同一个群，这份备注就该不一样。
     */
    @Test
    void getGroupMembersShouldBackfillRequesterOwnFriendRemark() {
        ImGroupMemberPo self = new ImGroupMemberPo().setGroupId(1000L).setUserId(1L)
                .setMemberStatus((short) 1).setGroupRole((short) 0);
        ImGroupMemberPo other = new ImGroupMemberPo().setGroupId(1000L).setUserId(2L)
                .setMemberStatus((short) 1).setGroupRole((short) 0).setGroupNickname("群里的老王");
        when(groupDomainRepository.findGroupMember(1000L, 1L)).thenReturn(self);
        when(groupDomainRepository.listGroupMembers(1000L)).thenReturn(List.of(self, other));
        when(groupDomainRepository.listUsersByIds(any())).thenReturn(List.of());
        // 请求者 1 给成员 2 起了备注「老王」
        when(friendshipRelationRepository.listFriendshipsByIds(eq(1L), any()))
                .thenReturn(List.of(new ImFriendshipPo().setUserId(1L).setFriendId(2L).setRemark("老王")));

        GroupDto dto = new GroupDto();
        dto.setGroupId(1000L);
        dto.setUserId(1L);
        groupService.getGroupMembers(dto);

        // 必须按请求者本人（1L）查——拿群主/别人的备注就是串号泄露
        verify(friendshipRelationRepository).listFriendshipsByIds(eq(1L), argThat(ids ->
                ids.containsAll(List.of(1L, 2L))));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<Long, GroupMemberItemVo>> captor = ArgumentCaptor.forClass(Map.class);
        verify(groupMapper).toMembersMapVo(captor.capture());
        Map<Long, GroupMemberItemVo> vos = captor.getValue();
        // 成员 2：我的备注「老王」与他的群昵称「群里的老王」并存，由客户端按优先级取舍
        assertThat(vos.get(2L).getFriendRemark()).isEqualTo("老王");
        assertThat(vos.get(2L).getGroupNickname()).isEqualTo("群里的老王");
        // 自己没给自己设备注 → 不回填
        assertThat(vos.get(1L).getFriendRemark()).isNull();
    }

    /**
     * 禁言标记以 Redis 为准（与发送鉴权同源）：DB is_allow_mute 即便显示「允许」，
     * 只要 Redis 判定禁言，成员列表就应显示禁言——从而定时禁言到期后能随 Redis 自动解除。
     */
    @Test
    void getGroupMembersShouldReflectRedisMuteStateNotDbFlag() {
        ImGroupMemberPo self = new ImGroupMemberPo().setGroupId(1000L).setUserId(1L)
                .setMemberStatus((short) 1).setGroupRole((short) 0).setIsAllowMute((short) 1);
        ImGroupMemberPo other = new ImGroupMemberPo().setGroupId(1000L).setUserId(2L)
                .setMemberStatus((short) 1).setGroupRole((short) 0).setIsAllowMute((short) 1); // DB 显示未禁言
        when(groupDomainRepository.findGroupMember(1000L, 1L)).thenReturn(self);
        when(groupDomainRepository.listGroupMembers(1000L)).thenReturn(List.of(self, other));
        when(groupDomainRepository.listUsersByIds(any())).thenReturn(List.of());
        // Redis 说成员 2 当前被禁言（尽管其 DB is_allow_mute=1）
        when(muteService.mutedUsersInGroup(eq("1000"), any())).thenReturn(java.util.Set.of("2"));

        GroupDto dto = new GroupDto();
        dto.setGroupId(1000L);
        dto.setUserId(1L);
        groupService.getGroupMembers(dto);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<Long, GroupMemberItemVo>> captor = ArgumentCaptor.forClass(Map.class);
        verify(groupMapper).toMembersMapVo(captor.capture());
        Map<Long, GroupMemberItemVo> vos = captor.getValue();
        // 成员 2 展示为禁言（NO=不允许发言），成员 1 展示为正常（YES）
        assertThat(vos.get(2L).getMute()).isEqualTo(com.xy.lucky.core.enums.IMStatus.NO.getCode());
        assertThat(vos.get(1L).getMute()).isEqualTo(com.xy.lucky.core.enums.IMStatus.YES.getCode());
    }

    /**
     * 移交群主的第三步（更新 group.owner_id）失败时，必须回滚已提交的两次成员角色变更，
     * 否则成员表角色与 owner_id 永久矛盾。回滚须把原群主 becameOwnerTime 恢复为原值而非 now()。
     */
    @Test
    void transferOwnerShouldRollBackMemberRolesWhenGroupUpdateFails() {
        java.time.LocalDateTime originalOwnerTime = java.time.LocalDateTime.of(2020, 1, 1, 0, 0);
        ImGroupMemberPo currentOwner = new ImGroupMemberPo().setId(100L).setGroupId(10L).setUserId(1L)
                .setGroupRole((short) 1).setMemberStatus((short) 1).setBecameOwnerTime(originalOwnerTime);
        ImGroupMemberPo newOwner = new ImGroupMemberPo().setId(200L).setGroupId(10L).setUserId(2L)
                .setGroupRole((short) 0).setMemberStatus((short) 1);
        when(groupDomainRepository.findGroupMember(10L, 1L)).thenReturn(currentOwner);
        when(groupDomainRepository.findGroupMember(10L, 2L)).thenReturn(newOwner);
        when(groupDomainRepository.modifyGroupMember(any())).thenReturn(true);
        when(groupDomainRepository.queryGroup(10L)).thenReturn(new ImGroupPo().setGroupId(10L).setOwnerId(1L));
        when(groupDomainRepository.modifyGroup(any())).thenReturn(false); // 第三步失败，触发回滚

        GroupMemberDto dto = new GroupMemberDto();
        dto.setGroupId(10L);
        dto.setUserId(1L);
        dto.setTargetUserId(2L);
        assertThrows(GroupException.class, () -> groupService.transferOwner(dto));

        // 4 次成员写：步骤1(旧→member)、步骤2(新→owner)、回滚(新→member)、回滚(旧→owner)
        ArgumentCaptor<ImGroupMemberPo> captor = ArgumentCaptor.forClass(ImGroupMemberPo.class);
        verify(groupDomainRepository, times(4)).modifyGroupMember(captor.capture());
        List<ImGroupMemberPo> writes = captor.getAllValues();
        ImGroupMemberPo rollbackNew = writes.get(2);
        ImGroupMemberPo rollbackOld = writes.get(3);
        assertThat(rollbackNew.getId()).isEqualTo(200L);
        assertThat(rollbackNew.getGroupRole()).isEqualTo((short) 0);
        assertThat(rollbackOld.getId()).isEqualTo(100L);
        assertThat(rollbackOld.getGroupRole()).isEqualTo((short) 1);
        // 关键：恢复原「成为群主时间」，不能被 now() 篡改
        assertThat(rollbackOld.getBecameOwnerTime()).isEqualTo(originalOwnerTime);
    }

    /** 群备注是私有的：只广播本人多端，绝不能走全群扇出（notifyGroupMembers 或 1005）。 */
    @Test
    void updateGroupRemarkShouldNotifyOwnerOnlyAndNeverFanOutToGroup() {
        givenNormalMember(1000L, 1L);
        when(groupDomainRepository.updateGroupMemberProfile(any(), any(), any(), any())).thenReturn(true);

        GroupMemberDto dto = new GroupMemberDto();
        dto.setGroupId(1000L);
        dto.setUserId(1L);
        dto.setRemark("产品群");

        groupService.updateGroupMember(dto);

        verify(notificationCenter).notify(eq("1"), argThat(e ->
                e.type() == NotificationEventType.GROUP_REMARK_UPDATED));
        verify(notificationCenter, never()).notifyGroupMembers(any(), any(), any(), any(), any());
        verify(groupDomainRepository, never()).sendGroupAction(any());
    }

    /** 只改群昵称时不发备注通知（昵称公开、备注私有，不同轨）。 */
    @Test
    void updateGroupMemberNicknameOnlyShouldNotEmitRemarkEvent() {
        givenNormalMember(1000L, 1L);
        when(groupDomainRepository.updateGroupMemberProfile(any(), any(), any(), any())).thenReturn(true);

        GroupMemberDto dto = new GroupMemberDto();
        dto.setGroupId(1000L);
        dto.setUserId(1L);
        dto.setGroupNickname("小明");

        groupService.updateGroupMember(dto);

        verify(groupDomainRepository).updateGroupMemberProfile(1000L, 1L, "小明", null);
        verify(notificationCenter, never()).notify(any(), argThat(e ->
                e.type() == NotificationEventType.GROUP_REMARK_UPDATED));
    }

    /**
     * 群昵称公开：全群广播，但走业务通知轨而非 1005——1005 会落库成真实群消息，
     * 给全群未读 +1 并顶掉会话摘要（改个昵称不该冒红点）。
     */
    @Test
    void updateGroupNicknameShouldBroadcastToGroupWithoutEmittingGroupMessage() {
        givenNormalMember(1000L, 1L);
        when(groupDomainRepository.updateGroupMemberProfile(any(), any(), any(), any())).thenReturn(true);

        GroupMemberDto dto = new GroupMemberDto();
        dto.setGroupId(1000L);
        dto.setUserId(1L);
        dto.setGroupNickname("小明");

        groupService.updateGroupMember(dto);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> extra = ArgumentCaptor.forClass(Map.class);
        verify(notificationCenter).notifyGroupMembers(eq(1000L),
                eq(NotificationEventType.GROUP_MEMBER_UPDATED), eq(1L), eq(1L), extra.capture());
        assertThat(extra.getValue()).containsEntry("nickname", "小明");
        // 关键：不得产生群消息——否则全群未读 +1、会话摘要被顶掉，即「不留灰条」的诉求破功
        verify(groupDomainRepository, never()).sendGroupAction(any());
    }

    /** 清空群昵称同样要广播，extra.nickname 为空串 → 客户端回退显示用户昵称。 */
    @Test
    void clearGroupNicknameShouldBroadcastEmptyNickname() {
        givenNormalMember(1000L, 1L);
        when(groupDomainRepository.updateGroupMemberProfile(any(), any(), any(), any())).thenReturn(true);

        GroupMemberDto dto = new GroupMemberDto();
        dto.setGroupId(1000L);
        dto.setUserId(1L);
        dto.setGroupNickname("");

        groupService.updateGroupMember(dto);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> extra = ArgumentCaptor.forClass(Map.class);
        verify(notificationCenter).notifyGroupMembers(eq(1000L),
                eq(NotificationEventType.GROUP_MEMBER_UPDATED), eq(1L), eq(1L), extra.capture());
        assertThat(extra.getValue()).containsEntry("nickname", "");
    }

    /**
     * 隐私红线：同时改昵称+备注时，全群扇出里**只能**有昵称。
     * 备注一旦混进全群广播，等于把私有备注公开给整个群。
     */
    @Test
    void updatingBothShouldNeverLeakRemarkIntoGroupBroadcast() {
        givenNormalMember(1000L, 1L);
        when(groupDomainRepository.updateGroupMemberProfile(any(), any(), any(), any())).thenReturn(true);

        GroupMemberDto dto = new GroupMemberDto();
        dto.setGroupId(1000L);
        dto.setUserId(1L);
        dto.setGroupNickname("小明");
        dto.setRemark("私密备注");

        groupService.updateGroupMember(dto);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> extra = ArgumentCaptor.forClass(Map.class);
        verify(notificationCenter).notifyGroupMembers(eq(1000L),
                eq(NotificationEventType.GROUP_MEMBER_UPDATED), eq(1L), eq(1L), extra.capture());
        assertThat(extra.getValue()).doesNotContainKey("remark");
        assertThat(extra.getValue().toString()).doesNotContain("私密备注");
        // 备注仍应单独通知本人多端
        verify(notificationCenter).notify(eq("1"), argThat(e ->
                e.type() == NotificationEventType.GROUP_REMARK_UPDATED));
    }

    /** 两个字段都不传 = 空操作：不写库、不广播（避免白白 bump update_time）。 */
    @Test
    void updateGroupMemberWithNoFieldsShouldBeNoOp() {
        givenNormalMember(1000L, 1L);

        GroupMemberDto dto = new GroupMemberDto();
        dto.setGroupId(1000L);
        dto.setUserId(1L);

        assertThat(groupService.updateGroupMember(dto).isSuccess()).isTrue();
        verify(groupDomainRepository, never()).updateGroupMemberProfile(any(), any(), any(), any());
        verify(notificationCenter, never()).notify(any(), any());
    }

    /** 已退群的人不能再改自己的群昵称/备注——成员行仍在表里（queryOne 不筛 status），只是状态变了。 */
    @Test
    void updateGroupMemberShouldRejectExitedMember() {
        when(groupDomainRepository.findGroupMember(1000L, 1L)).thenReturn(
                ImGroupMemberPo.builder().groupId(1000L).userId(1L)
                        .memberStatus((short) 2).groupRole((short) 0).build());

        GroupMemberDto dto = new GroupMemberDto();
        dto.setGroupId(1000L);
        dto.setUserId(1L);
        dto.setRemark("产品群");

        assertThrows(GroupException.class, () -> groupService.updateGroupMember(dto));
        verify(groupDomainRepository, never()).updateGroupMemberProfile(any(), any(), any(), any());
    }

    // ==================== 入群申请幂等 / 解散清理 / 自批拦截 / 策略清理 / 批量取资料 ====================

    private static ImGroupMemberPo member(Long groupId, Long userId, short role) {
        return new ImGroupMemberPo().setId(userId * 10).setGroupId(groupId).setUserId(userId)
                .setGroupRole(role).setMemberStatus((short) 1);
    }

    /** 需审批模式：同一 (群,申请人) 已有 pending 申请 → 复用，不再建行、不再通知管理员。 */
    @Test
    void joinApprovalRequestShouldBeIdempotentWhenPendingExists() {
        GroupInviteDto dto = new GroupInviteDto();
        dto.setGroupId(10L);
        dto.setUserId(5L);
        dto.setInviterId(1L);
        dto.setApproveStatus(IMApproveStatus.APPROVED.getCode());
        when(groupDomainRepository.queryGroup(10L)).thenReturn(new ImGroupPo().setGroupId(10L).setOwnerId(1L));
        when(groupDomainRepository.queryGroupExt(10L)).thenReturn(new ImGroupExtPo().setGroupId(10L).setJoinType((short) 2));
        when(groupDomainRepository.listInviteRequests(10L, IMApproveStatus.PENDING.getCode().shortValue()))
                .thenReturn(List.of(new ImGroupInviteRequestPo().setGroupId(10L).setApplyUserId(5L)
                        .setInviteStatus(IMApproveStatus.PENDING.getCode().shortValue())));
        when(groupMapper.toTextResult(anyString())).thenAnswer(inv -> new GroupTextResultVo(inv.getArgument(0)));

        groupService.approveGroupInvite(dto);

        verify(groupDomainRepository, never()).createInviteRequest(any());
        verify(notificationCenter, never()).notify(anyString(), any());
    }

    /** 需审批模式：无 pending 时才建行并通知管理员。 */
    @Test
    void joinApprovalRequestShouldCreateAndNotifyAdminsWhenNoPending() {
        GroupInviteDto dto = new GroupInviteDto();
        dto.setGroupId(10L);
        dto.setUserId(5L);
        dto.setInviterId(1L);
        dto.setApproveStatus(IMApproveStatus.APPROVED.getCode());
        when(groupDomainRepository.queryGroup(10L)).thenReturn(new ImGroupPo().setGroupId(10L).setOwnerId(1L));
        when(groupDomainRepository.queryGroupExt(10L)).thenReturn(new ImGroupExtPo().setGroupId(10L).setJoinType((short) 2));
        when(groupDomainRepository.listInviteRequests(10L, IMApproveStatus.PENDING.getCode().shortValue())).thenReturn(List.of());
        when(groupDomainRepository.listGroupMembers(10L)).thenReturn(List.of(member(10L, 1L, (short) 1)));
        when(bizIdService.nextGroupInviteId()).thenReturn(100L, 101L);
        when(groupMapper.toPendingInviteRequest(eq(10L), eq(5L), eq("入群申请"), eq(1L), any()))
                .thenReturn(new ImGroupInviteRequestPo().setGroupId(10L).setApplyUserId(5L).setApplyReason("入群申请"));
        when(groupDomainRepository.createInviteRequest(any())).thenReturn(true);
        when(groupMapper.toTextResult(anyString())).thenAnswer(inv -> new GroupTextResultVo(inv.getArgument(0)));

        groupService.approveGroupInvite(dto);

        verify(groupDomainRepository).createInviteRequest(any());
        verify(notificationCenter).notify(eq("1"), argThat(e -> e.type() == NotificationEventType.GROUP_JOIN_REQUEST_CREATED));
    }

    /** 入群申请（理由=入群申请）的申请人不能自批；他人邀请（理由为自由文本）被邀请人可自处理。 */
    @Test
    void approveByRequestIdShouldRejectSelfApprovalOfJoinApplication() {
        GroupInviteDto dto = new GroupInviteDto();
        dto.setRequestId(100L);
        dto.setUserId(5L);
        dto.setApproveStatus(IMApproveStatus.APPROVED.getCode());
        when(groupDomainRepository.findInviteRequest(100L)).thenReturn(new ImGroupInviteRequestPo()
                .setId(1L).setApplyId(100L).setGroupId(10L).setApplyUserId(5L).setApplyReason("入群申请")
                .setInviteStatus(IMApproveStatus.PENDING.getCode().shortValue()));
        when(groupDomainRepository.queryGroup(10L)).thenReturn(new ImGroupPo().setGroupId(10L).setOwnerId(1L));
        // 申请人不在群 → 非管理员 → 拒绝
        when(groupDomainRepository.findGroupMember(10L, 5L)).thenReturn(null);

        assertThrows(GroupException.class, () -> groupService.approveGroupInvite(dto));
        verify(groupDomainRepository, never()).createGroupMembersBatch(any());
        verify(groupDomainRepository, never()).modifyInviteRequest(any());
    }

    @Test
    void approveByRequestIdShouldAllowInviteeToAcceptInvitation() {
        GroupInviteDto dto = new GroupInviteDto();
        dto.setRequestId(100L);
        dto.setUserId(5L);
        dto.setInviterId(1L);
        dto.setApproveStatus(IMApproveStatus.APPROVED.getCode());
        when(groupDomainRepository.findInviteRequest(100L)).thenReturn(new ImGroupInviteRequestPo()
                .setId(1L).setApplyId(100L).setGroupId(10L).setApplyUserId(5L).setApplyReason("join us")
                .setInviteStatus(IMApproveStatus.PENDING.getCode().shortValue()));
        when(groupDomainRepository.queryGroup(10L)).thenReturn(new ImGroupPo().setGroupId(10L).setOwnerId(1L));
        when(groupDomainRepository.findGroupMember(10L, 5L)).thenReturn(null);
        when(bizIdService.nextGroupMemberId()).thenReturn(200L);
        when(bizIdService.nextGroupMemberSortId()).thenReturn(1L);
        when(groupDomainRepository.createGroupMembersBatch(any())).thenReturn(true);
        when(groupDomainRepository.countGroupMembers(10L)).thenReturn(2L);
        when(groupDomainRepository.modifyGroup(any())).thenReturn(true);
        when(groupDomainRepository.modifyInviteRequest(any())).thenReturn(true);
        when(groupMapper.toTextResult(anyString())).thenAnswer(inv -> new GroupTextResultVo(inv.getArgument(0)));

        groupService.approveGroupInvite(dto);

        verify(groupDomainRepository).createGroupMembersBatch(argThat(members -> {
            List<ImGroupMemberPo> list = (List<ImGroupMemberPo>) members;
            return list.size() == 1 && list.get(0).getUserId().equals(5L);
        }));
        verify(groupDomainRepository).modifyInviteRequest(any());
    }

    /** 群已解散（查不到）：按申请单审批必须拒绝，不能再写成员行。 */
    @Test
    void approveByRequestIdShouldFailWhenGroupDismissed() {
        GroupInviteDto dto = new GroupInviteDto();
        dto.setRequestId(100L);
        dto.setUserId(5L);
        dto.setApproveStatus(IMApproveStatus.APPROVED.getCode());
        when(groupDomainRepository.findInviteRequest(100L)).thenReturn(new ImGroupInviteRequestPo()
                .setId(1L).setApplyId(100L).setGroupId(10L).setApplyUserId(5L).setApplyReason("join us")
                .setInviteStatus(IMApproveStatus.PENDING.getCode().shortValue()));
        when(groupDomainRepository.queryGroup(10L)).thenReturn(null);

        assertThrows(GroupException.class, () -> groupService.approveGroupInvite(dto));
        verify(groupDomainRepository, never()).createGroupMembersBatch(any());
    }

    /** 解散：批量拒绝 pending 申请 + 通知申请人 + 清群策略键。 */
    @Test
    void dismissGroupShouldRejectPendingRequestsAndEvictPolicies() {
        GroupDto dto = new GroupDto();
        dto.setGroupId(10L);
        dto.setUserId(1L);
        when(groupDomainRepository.findGroupMember(10L, 1L)).thenReturn(member(10L, 1L, (short) 1));
        when(groupDomainRepository.queryGroup(10L)).thenReturn(new ImGroupPo().setGroupId(10L).setOwnerId(1L));
        when(groupDomainRepository.listGroupMembers(10L)).thenReturn(List.of(member(10L, 1L, (short) 1), member(10L, 2L, (short) 0)));
        when(groupDomainRepository.listInviteRequests(10L, IMApproveStatus.PENDING.getCode().shortValue()))
                .thenReturn(List.of(new ImGroupInviteRequestPo().setApplyId(100L).setGroupId(10L).setApplyUserId(7L)));
        when(groupDomainRepository.modifyPendingInviteRequestsByGroup(10L, IMApproveStatus.REJECTED.getCode().shortValue(), 1L)).thenReturn(1);
        when(groupDomainRepository.removeGroup(10L)).thenReturn(true);

        groupService.dismissGroup(dto);

        verify(groupDomainRepository).modifyPendingInviteRequestsByGroup(10L, IMApproveStatus.REJECTED.getCode().shortValue(), 1L);
        verify(notificationCenter).notify(eq("7"), argThat(e -> e.type() == NotificationEventType.GROUP_INVITE_HANDLED));
        verify(groupMemberPolicyEvictor).evictGroup(eq(10L), argThat(ids -> ids.containsAll(List.of(1L, 2L))));
        verify(groupDomainRepository).removeGroup(10L);
    }

    @Test
    void kickAndQuitShouldEvictMemberPolicy() {
        GroupMemberDto kick = new GroupMemberDto();
        kick.setGroupId(10L);
        kick.setUserId(1L);
        kick.setTargetUserId(2L);
        when(groupDomainRepository.findGroupMember(10L, 1L)).thenReturn(member(10L, 1L, (short) 1));
        when(groupDomainRepository.findGroupMember(10L, 2L)).thenReturn(member(10L, 2L, (short) 0));
        when(groupDomainRepository.removeGroupMemberByPk(20L)).thenReturn(true);
        when(groupDomainRepository.queryGroup(10L)).thenReturn(new ImGroupPo().setGroupId(10L).setOwnerId(1L));
        when(groupDomainRepository.modifyGroup(any())).thenReturn(true);
        groupService.kickMember(kick);
        verify(groupMemberPolicyEvictor).evictMember(10L, 2L);

        GroupDto quit = new GroupDto();
        quit.setGroupId(10L);
        quit.setUserId(3L);
        when(groupDomainRepository.findGroupMember(10L, 3L)).thenReturn(member(10L, 3L, (short) 0));
        when(groupDomainRepository.removeGroupMemberByPk(30L)).thenReturn(true);
        groupService.quitGroup(quit);
        verify(groupMemberPolicyEvictor).evictMember(10L, 3L);
    }

    /** 批量邀请/直加：用户资料一次 listUsersByIds 取齐，不再逐人 findUser。 */
    @Test
    void inviteFlowsShouldBatchLoadUsersInsteadOfFindUserPerInvitee() {
        GroupInviteMembersDto request = new GroupInviteMembersDto()
                .setGroupId(10L)
                .setUserId(1L)
                .setMemberIds(List.of(2L, 3L))
                .setMessage("join us");
        ImGroupPo group = new ImGroupPo().setGroupId(10L).setOwnerId(1L).setGroupName("team");
        when(groupDomainRepository.queryGroup(10L)).thenReturn(group);
        when(groupDomainRepository.queryGroupExt(10L)).thenReturn(new ImGroupExtPo().setGroupId(10L).setJoinType((short) 1));
        when(groupDomainRepository.listGroupMembers(10L)).thenReturn(List.of(member(10L, 1L, (short) 1)));
        when(groupDomainRepository.listInviteRequests(10L, IMApproveStatus.PENDING.getCode().shortValue())).thenReturn(List.of());
        when(bizIdService.nextGroupMemberId()).thenReturn(200L, 201L);
        when(bizIdService.nextGroupMemberSortId()).thenReturn(1L, 2L);
        when(groupDomainRepository.createGroupMembersBatch(any())).thenReturn(true);
        when(groupDomainRepository.countGroupMembers(10L)).thenReturn(3L);
        when(groupDomainRepository.modifyGroup(any())).thenReturn(true);
        when(groupDomainRepository.listUsersByIds(any())).thenReturn(List.of(
                new ImUserDataPo().setUserId(1L).setNickname("A"),
                new ImUserDataPo().setUserId(2L).setNickname("B")));
        when(groupMapper.toTextResult("10")).thenReturn(new GroupTextResultVo("10"));

        groupService.inviteMembersToGroup(request);

        verify(groupDomainRepository, never()).findUser(anyLong());
        verify(groupDomainRepository, times(1)).listUsersByIds(argThat(ids -> ids.containsAll(List.of(1L, 2L, 3L))));
        ArgumentCaptor<IMGroupMessage> tip = ArgumentCaptor.forClass(IMGroupMessage.class);
        verify(groupDomainRepository, times(2)).sendGroupMessage(tip.capture());
        // 未查到资料的 3 号回退为 userId 文本
        assertThat(tip.getAllValues().stream()
                .map(m -> ((IMessage.TextMessageBody) m.getMessageBody()).getText()).toList())
                .containsExactlyInAnyOrder("\"A\" 邀请 \"B\" 加入群聊", "\"A\" 邀请 \"3\" 加入群聊");
    }
}
