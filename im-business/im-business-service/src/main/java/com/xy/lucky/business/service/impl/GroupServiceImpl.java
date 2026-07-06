package com.xy.lucky.business.service.impl;

import com.xy.lucky.business.api.dto.group.*;
import com.xy.lucky.business.api.vo.common.BooleanResultVo;
import com.xy.lucky.business.api.vo.group.*;
import com.xy.lucky.business.common.LockExecutor;
import com.xy.lucky.business.config.BusinessRpcClients;
import com.xy.lucky.business.domain.mapper.GroupMapper;
import com.xy.lucky.business.exception.GroupException;
import com.xy.lucky.business.repository.group.GroupDomainRepository;
import com.xy.lucky.business.service.GroupService;
import com.xy.lucky.business.service.GroupViewAssembler;
import com.xy.lucky.business.service.MuteService;
import com.xy.lucky.core.constants.IMConstant;
import com.xy.lucky.core.enums.*;
import com.xy.lucky.core.model.IMGroupAction;
import com.xy.lucky.core.model.IMGroupMessage;
import com.xy.lucky.core.model.IMSingleMessage;
import com.xy.lucky.core.model.IMessage;
import com.xy.lucky.domain.po.ImGroupExtPo;
import com.xy.lucky.domain.po.ImGroupInviteRequestPo;
import com.xy.lucky.domain.po.ImGroupMemberPo;
import com.xy.lucky.domain.po.ImGroupNoticePo;
import com.xy.lucky.domain.po.ImGroupPo;
import com.xy.lucky.domain.po.ImUserDataPo;
import com.xy.lucky.rpc.api.oss.vo.FileVo;
import com.xy.lucky.utils.id.IdUtils;
import com.xy.lucky.utils.image.GroupHeadImageUtils;
import com.xy.lucky.utils.time.DateTimeUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 群组服务实现
 *
 * @author xy
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class GroupServiceImpl implements GroupService {

    private static final short GROUP_ROLE_MEMBER = 0;
    private static final short GROUP_ROLE_OWNER = 1;
    private static final short GROUP_ROLE_ADMIN = 2;
    private static final short MEMBER_STATUS_NORMAL = 1;
    private static final short SWITCH_ON = 1;
    private static final short SWITCH_OFF = 0;

    /** 分布式锁前缀 */
    private static final String LOCK_PREFIX = "lock:group:";

    /** 群头像生成工具 */
    private final GroupHeadImageUtils groupHeadImageUtils = new GroupHeadImageUtils();

    private final GroupDomainRepository groupDomainRepository;
    private final BusinessRpcClients businessRpcClients;

    private final LockExecutor lockExecutor;

    private final MuteService muteService;

    private final GroupViewAssembler groupViewAssembler;

    private final GroupMapper groupMapper;

    /**
     * 获取群成员列表
     *
     * @param dto 群组信息（已在 Controller 层校验）
     * @return 成员映射表 (userId -> memberVo)
     */
    @Override
    public GroupMembersMapVo getGroupMembers(GroupDto dto) {
        validateGroupMembership(dto.getGroupId(), dto.getUserId());
        List<ImGroupMemberPo> members = groupDomainRepository.listGroupMembers(dto.getGroupId());
        if (CollectionUtils.isEmpty(members)) {
            return GroupMembersMapVo.empty();
        }

        List<Long> memberIds = members.stream().map(ImGroupMemberPo::getUserId).filter(Objects::nonNull).toList();
        Map<Long, ImUserDataPo> userMap = getUserMap(memberIds);

        Map<Long, GroupMemberItemVo> result = new HashMap<>(members.size());
        for (ImGroupMemberPo member : members) {
            if (member.getUserId() == null) {
                continue;
            }
            ImUserDataPo user = userMap.get(member.getUserId());
            GroupMemberItemVo vo = user != null
                    ? buildGroupMemberVo(member, user)
                    : buildGroupMemberVoWithoutProfile(member);
            result.put(member.getUserId(), vo);
        }
        return groupMapper.toMembersMapVo(result);
    }

    /**
     * 退出群聊
     *
     * @param dto 群组信息（已在 Controller 层校验）
     */
    @Override
    public void quitGroup(GroupDto dto) {
        String lockKey = LOCK_PREFIX + "quit:" + dto.getGroupId() + ":" + dto.getUserId();
        lockExecutor.execute(lockKey, () -> {
            ImGroupMemberPo member = groupDomainRepository.findGroupMember(dto.getGroupId(), dto.getUserId());
            if (member == null) {
                throw new GroupException("用户不在群聊中");
            }
            if (isOwner(member)) {
                throw new GroupException("群主不可退出群聊");
            }

            boolean success = Boolean.TRUE.equals(groupDomainRepository.removeGroupMemberByPk(member.getId()));
            if (success) {
                muteService.unmuteUserInGroup(String.valueOf(dto.getGroupId()), String.valueOf(dto.getUserId()));
                refreshGroupMemberCount(dto.getGroupId());
                generateGroupAvatar(dto.getGroupId());
                log.info("退出群聊成功: groupId={}, userId={}", dto.getGroupId(), dto.getUserId());
            }
        });
    }

    /**
     * 创建群聊
     */
    @Override
    public GroupTextResultVo createGroup(GroupCreateDto dto) {
        if (CollectionUtils.isEmpty(dto.getMemberIds())) {
            throw new GroupException("至少需要一个被邀请人");
        }
        List<Long> inviteMemberIds = dto.getMemberIds().stream()
                .filter(Objects::nonNull)
                .filter(id -> !Objects.equals(id, dto.getUserId()))
                .collect(Collectors.collectingAndThen(Collectors.toCollection(LinkedHashSet::new), ArrayList::new));
        if (CollectionUtils.isEmpty(inviteMemberIds)) {
            throw new GroupException("至少需要一个被邀请人");
        }

        Long groupId = businessRpcClients.getBizIdService().nextGroupId();
        String groupName = "默认群聊" + IdUtils.randomUUID().substring(0, 8);
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        try {
            ImGroupPo group = new ImGroupPo()
                    .setGroupId(groupId)
                    .setOwnerId(dto.getUserId())
                    .setGroupType((short) Optional.ofNullable(dto.getGroupType()).orElse(IMGroupType.PRIVATE.getCode()).intValue())
                    .setGroupName(StringUtils.hasText(dto.getGroupName()) ? dto.getGroupName() : groupName)
                    .setGroupStatus((short) 1)
                    .setMemberCount(inviteMemberIds.size() + 1);
            if (!Boolean.TRUE.equals(groupDomainRepository.createGroup(group))) {
                throw new GroupException("群信息创建失败");
            }
            if (!Boolean.TRUE.equals(groupDomainRepository.createGroupExt(defaultGroupExt(groupId)
                    .setJoinType(GroupViewAssembler.toSchemaJoinType(ImGroupJoinStatus.APPROVE.getCode()))))) {
                throw new GroupException("群扩展配置创建失败");
            }

            List<ImGroupMemberPo> members = new ArrayList<>();
            members.add(buildMemberPo(groupId, dto.getUserId(), IMemberStatus.GROUP_OWNER, now));
            inviteMemberIds.forEach(id -> members.add(buildMemberPo(groupId, id, IMemberStatus.NORMAL, now)));

            if (!Boolean.TRUE.equals(groupDomainRepository.createGroupMembersBatch(members))) {
                throw new GroupException("群成员创建失败");
            }
            refreshGroupMemberCount(groupId);

            generateGroupAvatar(groupId);
            groupDomainRepository.sendGroupMessage(buildSystemMessage(groupId, "已加入群聊,请尽情聊天吧"));

            log.info("创建群聊成功: groupId={}, ownerId={}", groupId, dto.getUserId());
            return groupMapper.toTextResult(String.valueOf(groupId));
        } catch (RuntimeException ex) {
            compensateFailedGroupCreate(groupId, ex);
            throw ex;
        }
    }

    private void compensateFailedGroupCreate(Long groupId, RuntimeException cause) {
        log.warn("创建群聊失败，开始补偿清理: groupId={}, reason={}", groupId, cause.getMessage());
        try {
            groupDomainRepository.removeGroupMembersByGroup(groupId);
        } catch (Exception e) {
            log.warn("补偿删除群成员失败: groupId={}", groupId, e);
        }
        try {
            groupDomainRepository.removeGroupExt(groupId);
        } catch (Exception e) {
            log.warn("补偿删除群扩展失败: groupId={}", groupId, e);
        }
        try {
            groupDomainRepository.removeGroup(groupId);
        } catch (Exception e) {
            log.warn("补偿删除群失败: groupId={}", groupId, e);
        }
    }

    /**
     * 邀请用户加入已有群聊
     */
    @Override
    public GroupTextResultVo inviteMembersToGroup(GroupInviteMembersDto dto) {
        return groupMapper.toTextResult(inviteToGroup(dto));
    }

    /**
     * 审批群邀请
     *
     * @param dto 审批信息（已在 Controller 层校验）
     * @return 处理结果
     */
    @Override
    public GroupTextResultVo approveGroupInvite(GroupInviteDto dto) {
        if (dto.getRequestId() != null) {
            return groupMapper.toTextResult(handleInviteRequestApproval(dto));
        }

        if (IMApproveStatus.PENDING.getCode().equals(dto.getApproveStatus())) {
            return groupMapper.toTextResult("待处理群聊邀请");
        }
        if (IMApproveStatus.REJECTED.getCode().equals(dto.getApproveStatus())) {
            return groupMapper.toTextResult("已拒绝群聊邀请");
        }

        // 检查群是否存在及是否允许加入
        ImGroupPo group = groupDomainRepository.queryGroup(dto.getGroupId());
        if (group == null) {
            throw new GroupException("群不存在");
        }
        ImGroupExtPo groupExt = loadGroupExt(dto.getGroupId());
        int joinMode = GroupViewAssembler.toBusinessJoinType(groupExt.getJoinType());

        if (ImGroupJoinStatus.BAN.getCode().equals(joinMode)) {
            return groupMapper.toTextResult("群不允许加入");
        }

        if (ImGroupJoinStatus.APPROVE.getCode().equals(joinMode)) {
            sendJoinApprovalRequest(dto.getGroupId(), dto.getInviterId(), dto.getUserId(), group);
            return groupMapper.toTextResult("已发送入群验证请求，等待审核");
        }

        return groupMapper.toTextResult(processDirectJoin(dto.getGroupId(), dto.getUserId(), dto.getInviterId()));
    }

    /**
     * 查询群入群/邀请申请列表。
     */
    @Override
    public GroupInviteRequestListVo listGroupInviteRequests(GroupInviteListQueryDto dto) {
        validateAdminPermission(dto.getGroupId(), dto.getUserId());
        Short status = dto.getInviteStatus() != null
                ? dto.getInviteStatus().shortValue()
                : IMApproveStatus.PENDING.getCode().shortValue();
        List<ImGroupInviteRequestPo> requests =
                groupDomainRepository.listInviteRequests(dto.getGroupId(), status);
        if (CollectionUtils.isEmpty(requests)) {
            return GroupInviteRequestListVo.empty();
        }

        requests.sort(Comparator.comparing(
                ImGroupInviteRequestPo::getCreateTime,
                Comparator.nullsLast(Comparator.reverseOrder())));

        List<Long> userIds = requests.stream()
                .map(ImGroupInviteRequestPo::getApplyUserId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<Long, ImUserDataPo> userMap = Optional.ofNullable(groupDomainRepository.listUsersByIds(userIds))
                .orElseGet(Collections::emptyList)
                .stream()
                .filter(Objects::nonNull)
                .collect(Collectors.toMap(ImUserDataPo::getUserId, Function.identity(), (a, b) -> a));

        List<GroupInviteRequestItemVo> items = requests.stream()
                .map(req -> groupMapper.toInviteItem(req, userMap.get(req.getApplyUserId())))
                .toList();
        return groupMapper.toInviteListVo(items);
    }

    /**
     * 获取群信息
     *
     * @param dto 查询条件（已在 Controller 层校验）
     * @return 群信息
     */
    @Override
    public GroupDetailVo groupInfo(GroupDto dto) {
        validateGroupMembership(dto.getGroupId(), dto.getUserId());
        ImGroupPo group = Optional.ofNullable(groupDomainRepository.queryGroup(dto.getGroupId()))
                .orElseThrow(() -> new GroupException("群组不存在"));
        return groupViewAssembler.toGroupDetailVo(group);
    }

    /**
     * 更新群信息
     *
     * @param dto 群信息（已在 Controller 层校验）
     * @return 是否成功
     */
    @Override
    public BooleanResultVo updateGroupInfo(GroupDto dto) {
        Optional.ofNullable(groupDomainRepository.queryGroup(dto.getGroupId()))
                .orElseThrow(() -> new GroupException("群组不存在"));
        validateAdminPermission(dto.getGroupId(), dto.getUserId());

        ImGroupPo update = new ImGroupPo().setGroupId(dto.getGroupId());
        if (StringUtils.hasText(dto.getGroupName())) {
            update.setGroupName(dto.getGroupName());
        }
        if (StringUtils.hasText(dto.getAvatar())) {
            update.setGroupAvatar(dto.getAvatar());
        }
        if (StringUtils.hasText(dto.getIntroduction())) {
            update.setGroupRemark(dto.getIntroduction());
        }

        if (!groupDomainRepository.modifyGroup(update)) {
            throw new GroupException("更新群信息失败");
        }
        if (StringUtils.hasText(dto.getNotification())) {
            upsertTopNotice(dto.getGroupId(), dto.getUserId(), dto.getNotification());
        }

        log.info("更新群信息成功: groupId={}", dto.getGroupId());
        return groupMapper.toBooleanResult(true);
    }

    /**
     * 更新群成员信息
     *
     * @param dto 成员信息（已在 Controller 层校验）
     * @return 是否成功
     */
    @Override
    public BooleanResultVo updateGroupMember(GroupMemberDto dto) {
        ImGroupMemberPo member = Optional.ofNullable(groupDomainRepository.findGroupMember(dto.getGroupId(), dto.getUserId()))
                .orElseThrow(() -> new GroupException("用户不在群聊中"));

        ImGroupMemberPo update = new ImGroupMemberPo().setId(member.getId());
        if (StringUtils.hasText(dto.getAlias())) {
            update.setGroupNickname(dto.getAlias());
        }

        if (!groupDomainRepository.modifyGroupMember(update)) {
            throw new GroupException("更新群成员信息失败");
        }

        log.info("更新群成员信息成功: groupId={}, userId={}", dto.getGroupId(), dto.getUserId());
        return groupMapper.toBooleanResult(true);
    }

    // ==================== 私有方法 ====================

    /**
     * 邀请入群（已有群）
     */
    private String inviteToGroup(GroupInviteMembersDto dto) {
        Long groupId = dto.getGroupId();

        String lockKey = LOCK_PREFIX + "invite:" + groupId + ":" + dto.getUserId();
        return lockExecutor.execute(lockKey, () -> {
            // 获取现有成员
            List<ImGroupMemberPo> existingMembers = groupDomainRepository.listGroupMembers(groupId);
            Set<Long> existingIds = existingMembers.stream()
                    .map(ImGroupMemberPo::getUserId)
                    .collect(Collectors.toSet());

            // 验证邀请者是否在群中
            if (!existingIds.contains(dto.getUserId())) {
                throw new GroupException("用户不在该群组中，不可邀请新成员");
            }

            // 过滤已在群中的用户
            List<Long> inviteeIds = Optional.ofNullable(dto.getMemberIds()).orElse(Collections.emptyList());
            Set<Long> pendingApplicantIds = groupDomainRepository
                    .listInviteRequests(groupId, IMApproveStatus.PENDING.getCode().shortValue())
                    .stream()
                    .map(ImGroupInviteRequestPo::getApplyUserId)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toSet());

            List<Long> newInvitees = inviteeIds.stream()
                    .filter(id -> !existingIds.contains(id))
                    .filter(id -> !pendingApplicantIds.contains(id))
                    .distinct()
                    .toList();

            if (newInvitees.isEmpty()) {
                return String.valueOf(groupId);
            }

            // 创建邀请请求
            LocalDateTime expireTime = LocalDateTime.now(ZoneOffset.UTC).plusDays(7);
            ImGroupPo group = groupDomainRepository.queryGroup(groupId);
            Long verifierId = Optional.ofNullable(group)
                    .map(ImGroupPo::getOwnerId)
                    .orElse(dto.getUserId());

            List<ImGroupInviteRequestPo> requests = newInvitees.stream()
                    .map(toId -> buildInviteRequest(groupId, toId, verifierId, dto.getMessage(), expireTime))
                    .toList();

            if (!Boolean.TRUE.equals(groupDomainRepository.createInviteRequestsBatch(requests))) {
                throw new GroupException("保存邀请请求失败");
            }

            // 发送邀请消息
            sendBatchInviteMessages(dto.getUserId(), requests, group);

            log.info("群邀请发送成功: groupId={}, inviter={}, invitees={}", groupId, dto.getUserId(), newInvitees.size());
            return String.valueOf(groupId);
        });
    }

    /**
     * 直接加入群聊
     */
    private String processDirectJoin(Long groupId, Long userId, Long inviterId) {
        String lockKey = LOCK_PREFIX + "join:" + groupId + ":" + userId;
        return lockExecutor.execute(lockKey, () -> {
            return Optional.ofNullable(groupDomainRepository.findGroupMember(groupId, userId))
                    .filter(this::isNormalMember)
                    .map(m -> "用户已加入群聊")
                    .orElseGet(() -> {
                        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
                        ImGroupMemberPo newMember = buildMemberPo(groupId, userId, IMemberStatus.NORMAL, now);
                        if (!Boolean.TRUE.equals(groupDomainRepository.createGroupMembersBatch(List.of(newMember)))) {
                            throw new GroupException("加入群聊失败");
                        }

                        updateGroupInfoAndNotify(groupId, inviterId, userId);

                        log.info("用户加入群聊成功: groupId={}, userId={}", groupId, userId);
                        return "成功加入群聊";
                    });
        });
    }

    /**
     * 更新群信息并发送通知
     */
    private void updateGroupInfoAndNotify(Long groupId, Long inviterId, Long userId) {
        refreshGroupMemberCount(groupId);
        List<ImGroupMemberPo> members = groupDomainRepository.listGroupMembers(groupId);
        if (Optional.ofNullable(members).map(List::size).orElse(0) < 10) {
            generateGroupAvatar(groupId);
        }
        sendJoinNotification(groupId, inviterId, userId);
    }

    /**
     * 生成群头像
     */
    private void generateGroupAvatar(Long groupId) {
        try {
            List<String> avatars = groupDomainRepository.listGroupMembers(groupId).stream()
                    .map(ImGroupMemberPo::getUserId)
                    .filter(Objects::nonNull)
                    .distinct()
                    .limit(9)
                    .collect(Collectors.collectingAndThen(Collectors.toList(), this::getUserMap))
                    .values().stream()
                    .map(ImUserDataPo::getAvatar)
                    .filter(StringUtils::hasText)
                    .limit(9)
                    .toList();
            if (avatars.isEmpty()) {
                return;
            }
            File headFile = groupHeadImageUtils.getCombinationOfhead(avatars, "defaultGroupHead" + groupId);
            try (InputStream fileInputStream = new FileInputStream(headFile)) {
                FileVo fileVo = groupDomainRepository.uploadGroupAvatarFile("group-" + groupId + ".png", "image/png", fileInputStream.readAllBytes());
                Optional.ofNullable(fileVo)
                        .map(FileVo::getPath)
                        .filter(StringUtils::hasText)
                        .ifPresent(path -> groupDomainRepository.modifyGroup(new ImGroupPo().setGroupId(groupId).setGroupAvatar(path)));
            }
        } catch (Exception e) {
            log.warn("头像生成失败", e);
        }
    }

    // ==================== 辅助方法 ====================

    /**
     * 获取用户信息映射
     */
    private Map<Long, ImUserDataPo> getUserMap(List<Long> userIds) {
        if (CollectionUtils.isEmpty(userIds)) {
            return Collections.emptyMap();
        }
        List<ImUserDataPo> users = Optional.ofNullable(groupDomainRepository.listUsersByIds(userIds))
                .orElseGet(Collections::emptyList);
        return users.stream()
                .filter(Objects::nonNull)
                .collect(Collectors.toMap(ImUserDataPo::getUserId, Function.identity(), (a, b) -> a));
    }

    /**
     * 构建群成员 VO
     */
    private GroupMemberItemVo buildGroupMemberVo(ImGroupMemberPo member, ImUserDataPo user) {
        Integer mute = Boolean.TRUE.equals(isMuted(member)) ? IMStatus.NO.getCode() : IMStatus.YES.getCode();
        return groupMapper.toMemberItem(member, user, mute);
    }

    /**
     * 用户资料缺失时仍返回群成员，避免客户端显示「未知用户」。
     */
    private GroupMemberItemVo buildGroupMemberVoWithoutProfile(ImGroupMemberPo member) {
        Integer mute = Boolean.TRUE.equals(isMuted(member)) ? IMStatus.NO.getCode() : IMStatus.YES.getCode();
        String alias = member.getGroupNickname();
        String displayName = (alias != null && !alias.isBlank())
                ? alias
                : "用户" + member.getUserId();
        return new GroupMemberItemVo()
                .setUserId(member.getUserId())
                .setName(displayName)
                .setAvatar("")
                .setMute(mute)
                .setAlias(alias)
                .setRole(toBusinessRole(member.getGroupRole()))
                .setJoinType(member.getJoinSource());
    }

    /**
     * 构建成员 PO
     */
    private ImGroupMemberPo buildMemberPo(Long groupId, Long memberId, IMemberStatus role, LocalDateTime joinTime) {
        return ImGroupMemberPo.builder()
                .id(businessRpcClients.getBizIdService().nextGroupMemberId())
                .groupId(groupId)
                .userId(memberId)
                .groupRole(toSchemaGroupRole(role))
                .memberStatus(MEMBER_STATUS_NORMAL)
                .isVirtual(SWITCH_ON)
                .joinTime(joinTime)
                .isAllowMute(SWITCH_ON)
                .isAllowImage(SWITCH_ON)
                .isAllowVoice(SWITCH_ON)
                .memberSort(businessRpcClients.getBizIdService().nextGroupMemberSortId())
                .build();
    }

    /**
     * 处理基于申请单的群邀请审批。
     */
    private String handleInviteRequestApproval(GroupInviteDto dto) {
        ImGroupInviteRequestPo request = Optional.ofNullable(groupDomainRepository.findInviteRequest(dto.getRequestId()))
                .orElseThrow(() -> new GroupException("群申请不存在"));
        if (request.getInviteStatus() != null && !IMApproveStatus.PENDING.getCode().equals(request.getInviteStatus().intValue())) {
            return "群申请已处理";
        }
        validateInviteRequestNotExpired(request);
        validateInviteApprovalPermission(request, dto);

        if (IMApproveStatus.REJECTED.getCode().equals(dto.getApproveStatus())) {
            ImGroupInviteRequestPo rejectUpdate = new ImGroupInviteRequestPo()
                    .setId(request.getId())
                    .setInviteStatus(dto.getApproveStatus().shortValue())
                    .setOperatorId(dto.getUserId())
                    .setHandleTime(LocalDateTime.now(ZoneOffset.UTC));
            if (!Boolean.TRUE.equals(groupDomainRepository.modifyInviteRequest(rejectUpdate))) {
                throw new GroupException("更新群申请状态失败");
            }
            return "已拒绝群聊邀请";
        }

        String result = processDirectJoin(
                request.getGroupId(),
                request.getApplyUserId(),
                resolveInviterForJoin(request, dto));
        ImGroupInviteRequestPo approveUpdate = new ImGroupInviteRequestPo()
                .setId(request.getId())
                .setInviteStatus(dto.getApproveStatus().shortValue())
                .setOperatorId(dto.getUserId())
                .setHandleTime(LocalDateTime.now(ZoneOffset.UTC));
        if (!Boolean.TRUE.equals(groupDomainRepository.modifyInviteRequest(approveUpdate))) {
            throw new GroupException("更新群申请状态失败");
        }
        return result;
    }

    /**
     * 构建邀请请求
     */
    private ImGroupInviteRequestPo buildInviteRequest(Long groupId, Long inviteeId,
                                                      Long verifierId, String message, LocalDateTime expireTime) {
        return groupMapper.toPendingInviteRequest(groupId, inviteeId, message, verifierId, expireTime)
                .setId(businessRpcClients.getBizIdService().nextGroupInviteId())
                .setApplyId(businessRpcClients.getBizIdService().nextGroupInviteId());
    }

    /**
     * 构建系统消息
     */
    private IMGroupMessage buildSystemMessage(Long groupId, String message) {
        return IMGroupMessage.builder()
                .groupId(String.valueOf(groupId))
                .fromId(IMConstant.SYSTEM)
                .messageContentType(IMessageContentType.TIP.getCode())
                .messageType(IMessageType.GROUP_MESSAGE.getCode())
                .messageTime(DateTimeUtils.getCurrentUTCTimestamp())
                .readStatus(IMessageReadStatus.UNREAD.getCode())
                .messageBody(new IMessage.TextMessageBody().setText(message))
                .build();
    }

    /**
     * 批量发送邀请消息
     */
    private void sendBatchInviteMessages(Long inviterId, List<ImGroupInviteRequestPo> requests, ImGroupPo group) {
        ImUserDataPo inviterInfo = groupDomainRepository.findUser(inviterId);
        for (ImGroupInviteRequestPo request : requests) {
            if (request.getApplyUserId() == null
                    || Objects.equals(inviterId, request.getApplyUserId())) {
                continue;
            }
            IMSingleMessage msg = IMSingleMessage.builder()
                    .messageTempId(businessRpcClients.getBizIdService().nextPrivateMessageId())
                    .fromId(String.valueOf(inviterId))
                    .toId(String.valueOf(request.getApplyUserId()))
                    .messageContentType(IMessageContentType.INVITE_TO_GROUP.getCode())
                    .messageTime(DateTimeUtils.getCurrentUTCTimestamp())
                    .messageType(IMessageType.SINGLE_MESSAGE.getCode())
                    .messageBody(new IMessage.GroupInviteMessageBody()
                            .setRequestId(String.valueOf(request.getApplyId()))
                            .setGroupId(String.valueOf(request.getGroupId()))
                            .setUserId(String.valueOf(request.getApplyUserId()))
                            .setGroupAvatar(group != null ? group.getGroupAvatar() : "")
                            .setGroupName(group != null ? group.getGroupName() : "")
                            .setInviterId(String.valueOf(inviterId))
                            .setInviterName(inviterInfo != null ? inviterInfo.getNickname() : String.valueOf(inviterId))
                            .setApproveStatus(IMApproveStatus.PENDING.getCode()))
                    .build();
            dispatchSingleMessage(msg);
        }
    }

    /**
     * 发送入群通知
     */
    private void sendJoinNotification(Long groupId, Long inviterId, Long userId) {
        ImUserDataPo invitee = groupDomainRepository.findUser(userId);
        ImUserDataPo inviter = groupDomainRepository.findUser(inviterId);
        String message = "\"" + (inviter != null ? inviter.getNickname() : inviterId) + "\" 邀请 \"" +
                (invitee != null ? invitee.getNickname() : userId) + "\" 加入群聊";
        groupDomainRepository.sendGroupMessage(buildSystemMessage(groupId, message));
    }

    /**
     * 发送入群审批请求给管理员
     */
    private void sendJoinApprovalRequest(Long groupId, Long inviterId, Long inviteeId, ImGroupPo group) {
        List<ImGroupMemberPo> members = groupDomainRepository.listGroupMembers(groupId);
        if (CollectionUtils.isEmpty(members)) {
            return;
        }

        // 获取管理员列表
        List<Long> adminIds = members.stream()
                .filter(this::isAdminRole)
                .map(ImGroupMemberPo::getUserId)
                .distinct()
                .toList();

        if (adminIds.isEmpty() && group != null && group.getOwnerId() != null) {
            adminIds = List.of(group.getOwnerId());
        }

        if (adminIds.isEmpty()) {
            return;
        }

        ImUserDataPo inviterInfo = groupDomainRepository.findUser(inviterId);
        ImGroupInviteRequestPo request = buildInviteRequest(groupId, inviteeId,
                group != null ? group.getOwnerId() : inviterId, "入群申请", LocalDateTime.now(ZoneOffset.UTC).plusDays(7));
        if (!Boolean.TRUE.equals(groupDomainRepository.createInviteRequest(request))) {
            throw new GroupException("入群审批请求创建失败");
        }
        for (Long adminId : adminIds) {
            if (Objects.equals(adminId, inviteeId)) {
                continue;
            }
            IMSingleMessage msg = IMSingleMessage.builder()
                    .messageTempId(businessRpcClients.getBizIdService().nextPrivateMessageId())
                    .fromId(String.valueOf(inviteeId))
                    .toId(String.valueOf(adminId))
                    .messageContentType(IMessageContentType.JOIN_APPROVE_GROUP.getCode())
                    .messageTime(DateTimeUtils.getCurrentUTCTimestamp())
                    .messageBody(new IMessage.GroupInviteMessageBody()
                            .setRequestId(String.valueOf(request.getApplyId()))
                            .setInviterId(String.valueOf(inviterId))
                            .setGroupId(String.valueOf(groupId))
                            .setUserId(String.valueOf(inviteeId))
                            .setGroupAvatar(group != null ? group.getGroupAvatar() : "")
                            .setGroupName(group != null ? group.getGroupName() : "")
                            .setInviterName(inviterInfo != null ? inviterInfo.getNickname() : String.valueOf(inviterId))
                            .setApproveStatus(IMApproveStatus.PENDING.getCode()))
                    .build();
            dispatchSingleMessage(msg);
        }
    }

    /**
     * 下发单聊消息，跳过收发人为同一人的异常路由。
     */
    private void dispatchSingleMessage(IMSingleMessage msg) {
        if (!StringUtils.hasText(msg.getFromId()) || !StringUtils.hasText(msg.getToId())) {
            log.warn("跳过无效单聊消息: fromId={}, toId={}", msg.getFromId(), msg.getToId());
            return;
        }
        if (msg.getFromId().equals(msg.getToId())) {
            log.warn("跳过发给自己的单聊消息: userId={}, contentType={}",
                    msg.getFromId(), msg.getMessageContentType());
            return;
        }
        groupDomainRepository.sendSingleMessage(msg);
    }

    // ==================== 群管理操作实现 ====================

    /**
     * 踢出群成员
     */
    @Override
    public void kickMember(GroupMemberDto dto) {
        String lockKey = LOCK_PREFIX + "kick:" + dto.getGroupId() + ":" + dto.getTargetUserId();
        lockExecutor.execute(lockKey, () -> {
            // 验证操作者权限
            ImGroupMemberPo operator = groupDomainRepository.findGroupMember(dto.getGroupId(), dto.getUserId());
            if (operator == null) {
                throw new GroupException("操作者不在群聊中");
            }

            // 只有群主和管理员可以踢人
            if (!isAdminRole(operator)) {
                throw new GroupException("无权限执行此操作");
            }

            // 查找目标成员
            ImGroupMemberPo target = groupDomainRepository.findGroupMember(dto.getGroupId(), dto.getTargetUserId());
            if (target == null) {
                throw new GroupException("目标用户不在群聊中");
            }

            // 管理员不能踢群主和其他管理员
            if (isAdmin(operator) && (isOwner(target) || isAdmin(target))) {
                    throw new GroupException("管理员无法移除群主或其他管理员");
            }

            // 群主不能踢自己
            if (dto.getUserId().equals(dto.getTargetUserId())) {
                throw new GroupException("不能移除自己");
            }

            // 执行踢人
            if (!Boolean.TRUE.equals(groupDomainRepository.removeGroupMemberByPk(target.getId()))) {
                throw new GroupException("移除成员失败");
            }
            refreshGroupMemberCount(dto.getGroupId());
            generateGroupAvatar(dto.getGroupId());

            // 清除该成员在群组中的禁言状态
            muteService.unmuteUserInGroup(String.valueOf(dto.getGroupId()), String.valueOf(dto.getTargetUserId()));

            // 发送群操作消息
            sendGroupOperationWithTarget(dto.getGroupId(), IMessageContentType.KICK_FROM_GROUP,
                    dto.getUserId(), dto.getTargetUserId(), "被移出群聊");

            log.info("踢出群成员成功: groupId={}, operator={}, target={}",
                    dto.getGroupId(), dto.getUserId(), dto.getTargetUserId());
        });
    }

    /**
     * 设置/取消管理员
     */
    @Override
    public void setAdmin(GroupMemberDto dto) {
        String lockKey = LOCK_PREFIX + "admin:" + dto.getGroupId() + ":" + dto.getTargetUserId();
        lockExecutor.execute(lockKey, () -> {
            // 验证操作者是否为群主
            ImGroupMemberPo operator = groupDomainRepository.findGroupMember(dto.getGroupId(), dto.getUserId());
            if (!isOwner(operator)) {
                throw new GroupException("只有群主可以设置管理员");
            }

            // 查找目标成员
            ImGroupMemberPo target = groupDomainRepository.findGroupMember(dto.getGroupId(), dto.getTargetUserId());
            if (target == null) {
                throw new GroupException("目标用户不在群聊中");
            }

            // 不能设置群主为管理员
            if (isOwner(target)) {
                throw new GroupException("不能更改群主的角色");
            }

            // 更新角色
            Integer oldRole = toBusinessRole(target.getGroupRole());
            Integer newRole = IMemberStatus.ADMIN.getCode().equals(dto.getRole())
                    ? IMemberStatus.ADMIN.getCode()
                    : IMemberStatus.NORMAL.getCode();

            target.setGroupRole(toSchemaGroupRole(newRole));
            if (!groupDomainRepository.modifyGroupMember(target)) {
                throw new GroupException("设置管理员失败");
            }

            // 发送群操作消息
            boolean isPromote = IMemberStatus.ADMIN.getCode().equals(newRole);
            IMessageContentType actionType = isPromote ? IMessageContentType.PROMOTE_TO_ADMIN : IMessageContentType.DEMOTE_FROM_ADMIN;
            String action = isPromote ? "被设为管理员" : "被取消管理员";
            Map<String, Object> extra = Map.of("newRole", newRole, "oldRole", oldRole);
            sendGroupOperationWithTarget(dto.getGroupId(), actionType,
                    dto.getUserId(), dto.getTargetUserId(), action, extra);

            log.info("设置管理员成功: groupId={}, target={}, role={}",
                    dto.getGroupId(), dto.getTargetUserId(), newRole);
        });
    }

    /**
     * 移交群主
     */
    @Override
    public void transferOwner(GroupMemberDto dto) {
        String lockKey = LOCK_PREFIX + "transfer:" + dto.getGroupId();
        lockExecutor.execute(lockKey, () -> {
            // 验证操作者是否为当前群主
            ImGroupMemberPo currentOwner = groupDomainRepository.findGroupMember(dto.getGroupId(), dto.getUserId());
            if (!isOwner(currentOwner)) {
                throw new GroupException("只有群主可以移交群主");
            }

            // 查找新群主
            ImGroupMemberPo newOwner = groupDomainRepository.findGroupMember(dto.getGroupId(), dto.getTargetUserId());
            if (newOwner == null) {
                throw new GroupException("目标用户不在群聊中");
            }

            // 不能移交给自己
            if (dto.getUserId().equals(dto.getTargetUserId())) {
                throw new GroupException("不能移交给自己");
            }

            // 更新原群主为普通成员
            ImGroupMemberPo oldOwnerUpdate = new ImGroupMemberPo()
                    .setId(currentOwner.getId())
                    .setGroupRole(GROUP_ROLE_MEMBER)
                    .setBecameOwnerTime(null);
            if (!groupDomainRepository.modifyGroupMember(oldOwnerUpdate)) {
                throw new GroupException("更新原群主角色失败");
            }

            // 更新新群主
            ImGroupMemberPo newOwnerUpdate = new ImGroupMemberPo()
                    .setId(newOwner.getId())
                    .setGroupRole(GROUP_ROLE_OWNER)
                    .setBecameOwnerTime(LocalDateTime.now(ZoneOffset.UTC));
            if (!groupDomainRepository.modifyGroupMember(newOwnerUpdate)) {
                // 回滚原群主角色
                groupDomainRepository.modifyGroupMember(new ImGroupMemberPo()
                        .setId(currentOwner.getId())
                        .setGroupRole(GROUP_ROLE_OWNER)
                        .setBecameOwnerTime(LocalDateTime.now(ZoneOffset.UTC)));
                throw new GroupException("设置新群主失败");
            }

            // 更新群信息
            ImGroupPo group = groupDomainRepository.queryGroup(dto.getGroupId());
            if (group != null) {
                group.setOwnerId(dto.getTargetUserId());
                groupDomainRepository.modifyGroup(group);
            }

            // 发送群操作消息
            Map<String, Object> extra = Map.of(
                    "oldOwner", dto.getUserId(),
                    "newOwner", dto.getTargetUserId()
            );
            sendGroupOperationWithTarget(dto.getGroupId(), IMessageContentType.TRANSFER_GROUP_OWNER,
                    dto.getUserId(), dto.getTargetUserId(), "成为新群主", extra);

            log.info("移交群主成功: groupId={}, oldOwner={}, newOwner={}",
                    dto.getGroupId(), dto.getUserId(), dto.getTargetUserId());
        });
    }

    /**
     * 设置群加入方式
     */
    @Override
    public void setJoinMode(GroupDto dto) {
        String lockKey = LOCK_PREFIX + "joinMode:" + dto.getGroupId();
        lockExecutor.execute(lockKey, () -> {
            // 验证操作者权限
            validateAdminPermission(dto.getGroupId(), dto.getUserId());

            // 验证加入方式参数
            ImGroupJoinStatus joinStatus = ImGroupJoinStatus.getByCode(dto.getApplyJoinType());
            if (joinStatus == null) {
                throw new GroupException("无效的加入方式");
            }

            ImGroupExtPo update = loadGroupExt(dto.getGroupId())
                    .setJoinType(GroupViewAssembler.toSchemaJoinType(dto.getApplyJoinType()));
            if (!Boolean.TRUE.equals(groupDomainRepository.createOrModifyGroupExt(update))) {
                throw new GroupException("设置加入方式失败");
            }

            // 发送群操作消息
            String description = "群加入方式已设置为：" + joinStatus.getDesc();
            Map<String, Object> extra = Map.of("joinMode", dto.getApplyJoinType());
            sendGroupOperationWithoutTarget(dto.getGroupId(), IMessageContentType.SET_GROUP_JOIN_MODE,
                    dto.getUserId(), description, extra);

            log.info("设置群加入方式成功: groupId={}, joinType={}",
                    dto.getGroupId(), joinStatus.getDesc());
        });
    }

    /**
     * 禁言/取消禁言成员
     */
    @Override
    public void muteMember(GroupMemberDto dto) {
        String lockKey = LOCK_PREFIX + "mute:" + dto.getGroupId() + ":" + dto.getTargetUserId();
        lockExecutor.execute(lockKey, () -> {
            // 验证操作者权限
            ImGroupMemberPo operator = groupDomainRepository.findGroupMember(dto.getGroupId(), dto.getUserId());
            if (operator == null) {
                throw new GroupException("操作者不在群聊中");
            }

            if (!isAdminRole(operator)) {
                throw new GroupException("无权限执行此操作");
            }

            // 查找目标成员
            ImGroupMemberPo target = groupDomainRepository.findGroupMember(dto.getGroupId(), dto.getTargetUserId());
            if (target == null) {
                throw new GroupException("目标用户不在群聊中");
            }

            // 管理员不能禁言群主和其他管理员
            if (isAdmin(operator) && (isOwner(target) || isAdmin(target))) {
                    throw new GroupException("无法禁言群主或其他管理员");
            }

            // 更新禁言状态
            long now = DateTimeUtils.getCurrentUTCTimestamp();
            boolean isMute = IMStatus.NO.getCode().equals(dto.getMute());
            Long muteEndTime = null;
            if (dto.getMuteDuration() != null && dto.getMuteDuration() > 0) {
                muteEndTime = now + dto.getMuteDuration() * 1000L;
            }

            if (isMute) {
                target.setIsAllowMute(SWITCH_OFF);
                // 更新 Redis 禁言状态
                muteService.muteUserInGroup(String.valueOf(dto.getGroupId()), String.valueOf(dto.getTargetUserId()), muteEndTime);
            } else {
                target.setIsAllowMute(SWITCH_ON);
                // 清除 Redis 禁言状态
                muteService.unmuteUserInGroup(String.valueOf(dto.getGroupId()), String.valueOf(dto.getTargetUserId()));
            }

            if (!groupDomainRepository.modifyGroupMember(target)) {
                throw new GroupException("更新禁言状态失败");
            }

            // 发送群操作消息
            IMessageContentType actionType = isMute ? IMessageContentType.MUTE_MEMBER : IMessageContentType.UNMUTE_MEMBER;
            String action = isMute ? "被禁言" : "被解除禁言";
            Map<String, Object> extra = new HashMap<>();
            extra.put("mute", dto.getMute());
            if (dto.getMuteDuration() != null) {
                extra.put("muteDuration", dto.getMuteDuration());
            }
            if (isMute && muteEndTime != null) {
                extra.put("muteEndTime", muteEndTime);
            }
            sendGroupOperationWithTarget(dto.getGroupId(), actionType,
                    dto.getUserId(), dto.getTargetUserId(), action, extra);

            log.info("禁言成员操作成功: groupId={}, target={}, mute={}, muteEndTime={}",
                    dto.getGroupId(), dto.getTargetUserId(), dto.getMute(), muteEndTime);
        });
    }

    /**
     * 全员禁言/取消全员禁言
     */
    @Override
    public void muteAll(GroupDto dto) {
        String lockKey = LOCK_PREFIX + "muteAll:" + dto.getGroupId();
        lockExecutor.execute(lockKey, () -> {
            // 验证操作者权限
            validateAdminPermission(dto.getGroupId(), dto.getUserId());

            boolean isMuteAll = IMStatus.NO.getCode().equals(dto.getMuteAll());
            ImGroupExtPo update = loadGroupExt(dto.getGroupId())
                    .setIsMuteAll(isMuteAll ? SWITCH_ON : SWITCH_OFF)
                    .setMuteAllUntil(null);
            if (!Boolean.TRUE.equals(groupDomainRepository.createOrModifyGroupExt(update))) {
                throw new GroupException("设置全员禁言失败");
            }

            // 更新 Redis 禁言状态
            if (isMuteAll) {
                // 开启全员禁言（永久禁言，null 表示永久）
                muteService.muteAllInGroup(String.valueOf(dto.getGroupId()), null);
            } else {
                // 关闭全员禁言
                muteService.unmuteAllInGroup(String.valueOf(dto.getGroupId()));
            }

            // 发送群操作消息
            IMessageContentType actionType = isMuteAll ? IMessageContentType.MUTE_ALL : IMessageContentType.UNMUTE_ALL;
            String description = isMuteAll ? "群主/管理员开启了全员禁言" : "群主/管理员关闭了全员禁言";
            Map<String, Object> extra = Map.of("muteAll", dto.getMuteAll());
            sendGroupOperationWithoutTarget(dto.getGroupId(), actionType, dto.getUserId(), description, extra);

            log.info("全员禁言操作成功: groupId={}, muteAll={}", dto.getGroupId(), dto.getMuteAll());
        });
    }

    /**
     * 解散群组
     */
    @Override
    public void dismissGroup(GroupDto dto) {
        String lockKey = LOCK_PREFIX + "dismiss:" + dto.getGroupId();
        lockExecutor.execute(lockKey, () -> {
            // 只有群主可以解散群
            ImGroupMemberPo operator = groupDomainRepository.findGroupMember(dto.getGroupId(), dto.getUserId());
            if (!isOwner(operator)) {
                throw new GroupException("只有群主可以解散群组");
            }

            // 发送解散通知（在删除成员前发送，确保所有成员能收到）
            sendGroupOperationWithoutTarget(dto.getGroupId(), IMessageContentType.REMOVE_GROUP,
                    dto.getUserId(), "群组已被群主解散", null);

            // 获取所有成员并删除
            List<ImGroupMemberPo> members = groupDomainRepository.listGroupMembers(dto.getGroupId());
            for (ImGroupMemberPo member : members) {
                muteService.unmuteUserInGroup(String.valueOf(dto.getGroupId()), String.valueOf(member.getUserId()));
            }
            groupDomainRepository.removeGroupMembersByGroup(dto.getGroupId());
            muteService.unmuteAllInGroup(String.valueOf(dto.getGroupId()));
            Optional.ofNullable(groupDomainRepository.listGroupNotices(dto.getGroupId()))
                    .orElseGet(Collections::emptyList)
                    .forEach(notice -> groupDomainRepository.removeGroupNotice(notice.getId()));
            groupDomainRepository.removeGroupExt(dto.getGroupId());

            if (!Boolean.TRUE.equals(groupDomainRepository.removeGroup(dto.getGroupId()))) {
                throw new GroupException("解散群组失败");
            }

            log.info("解散群组成功: groupId={}, operator={}", dto.getGroupId(), dto.getUserId());
        });
    }

    /**
     * 设置群公告
     */
    @Override
    public void setAnnouncement(GroupDto dto) {
        String lockKey = LOCK_PREFIX + "announcement:" + dto.getGroupId();
        lockExecutor.execute(lockKey, () -> {
            // 验证操作者权限
            validateAdminPermission(dto.getGroupId(), dto.getUserId());

            if (!upsertTopNotice(dto.getGroupId(), dto.getUserId(), dto.getNotification())) {
                throw new GroupException("设置群公告失败");
            }

            // 发送群操作消息
            String description = "群公告已更新：" + dto.getNotification();
            Map<String, Object> extra = Map.of("announcement", dto.getNotification());
            sendGroupOperationWithoutTarget(dto.getGroupId(), IMessageContentType.SET_GROUP_ANNOUNCEMENT,
                    dto.getUserId(), description, extra);

            log.info("设置群公告成功: groupId={}", dto.getGroupId());
        });
    }

    // ==================== 群管理辅助方法 ====================

    /**
     * 验证管理员权限
     */
    private void validateAdminPermission(Long groupId, Long userId) {
        ImGroupMemberPo operator = groupDomainRepository.findGroupMember(groupId, userId);
        if (operator == null) {
            throw new GroupException("操作者不在群聊中");
        }

        if (!isAdminRole(operator)) {
            throw new GroupException("无权限执行此操作");
        }
    }

    /**
     * 校验用户为群成员（查询群资料、成员列表等只读操作）。
     */
    private void validateGroupMembership(Long groupId, Long userId) {
        if (groupId == null || userId == null) {
            throw new GroupException("群组或用户参数无效");
        }
        ImGroupMemberPo member = groupDomainRepository.findGroupMember(groupId, userId);
        if (member == null || !isNormalMember(member)) {
            throw new GroupException("用户不在群聊中");
        }
    }

    /**
     * 校验群申请审批权限：被邀请人可处理自己的邀请；群主/管理员可处理入群申请。
     */
    private void validateInviteApprovalPermission(ImGroupInviteRequestPo request, GroupInviteDto dto) {
        if (Objects.equals(request.getApplyUserId(), dto.getUserId())) {
            return;
        }
        validateAdminPermission(request.getGroupId(), dto.getUserId());
    }

    /**
     * 校验群申请未过期。
     */
    private void validateInviteRequestNotExpired(ImGroupInviteRequestPo request) {
        if (request.getExpireTime() != null
                && LocalDateTime.now(ZoneOffset.UTC).isAfter(request.getExpireTime())) {
            throw new GroupException("群邀请或申请已过期");
        }
    }

    /**
     * 解析入群通知中的邀请人：优先使用客户端传入；被邀请人接受时用邀请人；管理员审批入群申请时用申请人。
     */
    private Long resolveInviterForJoin(ImGroupInviteRequestPo request, GroupInviteDto dto) {
        if (dto.getInviterId() != null) {
            return dto.getInviterId();
        }
        if (Objects.equals(request.getApplyUserId(), dto.getUserId())) {
            ImGroupPo group = groupDomainRepository.queryGroup(request.getGroupId());
            return group != null && group.getOwnerId() != null ? group.getOwnerId() : dto.getUserId();
        }
        return request.getApplyUserId();
    }

    /**
     * 发送群操作通知消息（结构化消息体）
     *
     * @param groupId       群组ID
     * @param operationType  操作类型
     * @param operatorId    操作者ID
     * @param targetId      目标用户ID（可为 null）
     * @param description   操作描述
     * @param extra         扩展数据
     */
    private void sendGroupOperationMessage(Long groupId, IMessageContentType operationType,
                                           Long operatorId, Long targetId,
                                           String description, Map<String, Object> extra) {
        // 获取群信息
        ImGroupPo group = groupDomainRepository.queryGroup(groupId);

        // 获取操作者信息
        ImUserDataPo operatorInfo = groupDomainRepository.findUser(operatorId);

        // 获取目标用户信息（如有）
        ImUserDataPo targetInfo = targetId == null ? null : groupDomainRepository.findUser(targetId);

        // 构建群操作消息体
        IMessage.GroupOperationMessageBody body = IMessage.GroupOperationMessageBody.builder()
                .operationType(operationType.getCode())
                .groupId(String.valueOf(groupId))
                .groupName(group != null ? group.getGroupName() : null)
                .groupAvatar(group != null ? group.getGroupAvatar() : null)
                .operatorId(String.valueOf(operatorId))
                .operatorName(operatorInfo != null ? operatorInfo.getNickname() : String.valueOf(operatorId))
                .targetUserId(targetId == null ? null : String.valueOf(targetId))
                .targetUserName(targetInfo != null ? targetInfo.getNickname() : (targetId == null ? null : String.valueOf(targetId)))
                .operationTime(DateTimeUtils.getCurrentUTCTimestamp())
                .description(description)
                .extra(extra)
                .build();

        // 构建群消息
        IMGroupAction message = IMGroupAction.builder()
                .groupId(String.valueOf(groupId))
                .fromId(IMConstant.SYSTEM)
                .messageContentType(IMessageContentType.GROUP_OPERATION.getCode())
                .messageType(IMessageType.GROUP_MESSAGE.getCode())
                .messageTime(DateTimeUtils.getCurrentUTCTimestamp())
                .readStatus(IMessageReadStatus.UNREAD.getCode())
                .messageBody(body)
                .build();

        groupDomainRepository.sendGroupAction(message);
    }

    /**
     * 发送带目标用户的群操作通知（便捷方法）
     */
    private void sendGroupOperationWithTarget(Long groupId, IMessageContentType operationType,
                                              Long operatorId, Long targetId, String action) {
        sendGroupOperationWithTarget(groupId, operationType, operatorId, targetId, action, null);
    }

    /**
     * 发送带目标用户的群操作通知（带扩展数据）
     */
    private void sendGroupOperationWithTarget(Long groupId, IMessageContentType operationType,
                                              Long operatorId, Long targetId,
                                              String action, Map<String, Object> extra) {
        ImUserDataPo operatorInfo = groupDomainRepository.findUser(operatorId);
        ImUserDataPo targetInfo = groupDomainRepository.findUser(targetId);
        String operatorName = operatorInfo != null ? operatorInfo.getNickname() : String.valueOf(operatorId);
        String targetName = targetInfo != null ? targetInfo.getNickname() : String.valueOf(targetId);
        String description = "\"" + operatorName + "\" 将 \"" + targetName + "\" " + action;

        sendGroupOperationMessage(groupId, operationType, operatorId, targetId, description, extra);
    }

    /**
     * 发送无目标用户的群操作通知（如全员禁言、解散群等）
     */
    private void sendGroupOperationWithoutTarget(Long groupId, IMessageContentType operationType,
                                                 Long operatorId, String description,
                                                 Map<String, Object> extra) {
        sendGroupOperationMessage(groupId, operationType, operatorId, null, description, extra);
    }

    /**
     * 构造群扩展默认配置，避免业务层继续依赖旧群字段。
     */
    private ImGroupExtPo defaultGroupExt(Long groupId) {
        return new ImGroupExtPo()
                .setGroupId(groupId)
                .setAllowMute(SWITCH_ON)
                .setAllowImage(SWITCH_ON)
                .setAllowVoice(SWITCH_ON)
                .setJoinType((short) 1)
                .setInviteType((short) 1)
                .setSearchType((short) 1)
                .setAllowAtAll(SWITCH_OFF)
                .setAllowRecall(SWITCH_ON)
                .setRecallTimeoutSec(120)
                .setIsMuteAll(SWITCH_OFF)
                .setMuteAllUntil(null)
                .setMaxStatement(0);
    }

    /**
     * 读取群扩展配置，不存在时返回默认值。
     */
    private ImGroupExtPo loadGroupExt(Long groupId) {
        return Optional.ofNullable(groupDomainRepository.queryGroupExt(groupId))
                .orElseGet(() -> defaultGroupExt(groupId));
    }

    /**
     * 业务角色枚举转为 schema 群角色编码。
     */
    private Short toSchemaGroupRole(IMemberStatus role) {
        return role == null ? GROUP_ROLE_MEMBER : toSchemaGroupRole(role.getCode());
    }

    /**
     * 业务角色编码转为 schema 群角色编码。
     */
    private Short toSchemaGroupRole(Integer businessRole) {
        if (businessRole == null) {
            return GROUP_ROLE_MEMBER;
        }
        return switch (businessRole) {
            case 0 -> GROUP_ROLE_OWNER;
            case 1 -> GROUP_ROLE_ADMIN;
            default -> GROUP_ROLE_MEMBER;
        };
    }

    /**
     * schema 群角色编码转为业务角色编码。
     */
    private Integer toBusinessRole(Short schemaRole) {
        if (schemaRole == null) {
            return IMemberStatus.NORMAL.getCode();
        }
        return switch (schemaRole) {
            case GROUP_ROLE_OWNER -> IMemberStatus.GROUP_OWNER.getCode();
            case GROUP_ROLE_ADMIN -> IMemberStatus.ADMIN.getCode();
            default -> IMemberStatus.NORMAL.getCode();
        };
    }

    /**
     * 判断成员是否为群主。
     */
    private boolean isOwner(ImGroupMemberPo member) {
        return member != null && Objects.equals(member.getGroupRole(), GROUP_ROLE_OWNER);
    }

    /**
     * 判断成员是否为管理员。
     */
    private boolean isAdmin(ImGroupMemberPo member) {
        return member != null && Objects.equals(member.getGroupRole(), GROUP_ROLE_ADMIN);
    }

    /**
     * 判断成员是否具备管理权限。
     */
    private boolean isAdminRole(ImGroupMemberPo member) {
        return isOwner(member) || isAdmin(member);
    }

    /**
     * 判断成员是否为有效在群成员。
     */
    private boolean isNormalMember(ImGroupMemberPo member) {
        return member != null && Objects.equals(member.getMemberStatus(), MEMBER_STATUS_NORMAL);
    }

    /**
     * 判断成员当前是否处于禁言状态。
     */
    private boolean isMuted(ImGroupMemberPo member) {
        return member != null && !Objects.equals(member.getIsAllowMute(), SWITCH_ON);
    }

    /**
     * 创建或更新当前置顶公告，并同步群公告版本。
     */
    private boolean upsertTopNotice(Long groupId, Long publisherId, String noticeContent) {
        if (!StringUtils.hasText(noticeContent)) {
            return false;
        }
        ImGroupPo group = Optional.ofNullable(groupDomainRepository.queryGroup(groupId))
                .orElseThrow(() -> new GroupException("群组不存在"));
        long nextNoticeVersion = Math.max(
                Optional.ofNullable(group.getNoticeVersion()).orElse(0L),
                Optional.ofNullable(groupDomainRepository.queryTopGroupNotice(groupId)).map(ImGroupNoticePo::getNoticeVersion).orElse(0L)
        ) + 1;

        ImGroupNoticePo topNotice = groupDomainRepository.queryTopGroupNotice(groupId);
        boolean success;
        if (topNotice == null) {
            success = Boolean.TRUE.equals(groupDomainRepository.createGroupNotice(new ImGroupNoticePo()
                    .setId(businessRpcClients.getBizIdService().nextGroupNoticeId())
                    .setGroupId(groupId)
                    .setNoticeContent(noticeContent)
                    .setIsTop(SWITCH_ON)
                    .setPublisherId(publisherId)
                    .setNoticeVersion(nextNoticeVersion)));
        } else {
            success = Boolean.TRUE.equals(groupDomainRepository.modifyGroupNotice(new ImGroupNoticePo()
                    .setId(topNotice.getId())
                    .setNoticeContent(noticeContent)
                    .setIsTop(SWITCH_ON)
                    .setPublisherId(publisherId)
                    .setNoticeVersion(nextNoticeVersion)));
        }
        if (!success) {
            return false;
        }
        return Boolean.TRUE.equals(groupDomainRepository.modifyGroup(new ImGroupPo()
                .setGroupId(groupId)
                .setNoticeVersion(nextNoticeVersion)));
    }

    /**
     * 依据当前有效成员回写群成员计数。
     */
    private void refreshGroupMemberCount(Long groupId) {
        long memberCount = Optional.ofNullable(groupDomainRepository.countGroupMembers(groupId)).orElse(0L);
        if (!Boolean.TRUE.equals(groupDomainRepository.modifyGroup(new ImGroupPo()
                .setGroupId(groupId)
                .setMemberCount(Math.toIntExact(memberCount))))) {
            throw new GroupException("更新群成员数量失败");
        }
    }

}
