package com.xy.lucky.business.service.impl;

import com.xy.lucky.business.common.LeafIdGenerator;
import com.xy.lucky.business.common.LockExecutor;
import com.xy.lucky.business.config.IdGeneratorConstant;
import com.xy.lucky.business.domain.dto.GroupDto;
import com.xy.lucky.business.domain.dto.GroupInviteDto;
import com.xy.lucky.business.domain.dto.GroupMemberDto;
import com.xy.lucky.business.domain.mapper.GroupInviteBeanMapper;
import com.xy.lucky.business.domain.mapper.GroupMemberBeanMapper;
import com.xy.lucky.business.domain.vo.GroupMemberVo;
import com.xy.lucky.business.domain.vo.GroupVo;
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
import com.xy.lucky.domain.po.*;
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
import java.util.*;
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
    private final LeafIdGenerator leafIdGenerator;

    private final GroupDomainRepository groupDomainRepository;

    private final LockExecutor lockExecutor;

    private final MuteService muteService;

    private final GroupViewAssembler groupViewAssembler;

    private final GroupMemberBeanMapper groupMemberBeanMapper;

    private final GroupInviteBeanMapper groupInviteBeanMapper;

    /**
     * 获取群成员列表
     *
     * @param dto 群组信息（已在 Controller 层校验）
     * @return 成员映射表 (userId -> memberVo)
     */
    @Override
    public Map<?, ?> getGroupMembers(GroupDto dto) {
        List<ImGroupMemberPo> members = groupDomainRepository.listGroupMembers(dto.getGroupId());
        if (CollectionUtils.isEmpty(members)) {
            return Collections.emptyMap();
        }

        // 批量获取用户信息
        List<Long> memberIds = members.stream().map(ImGroupMemberPo::getUserId).filter(Objects::nonNull).toList();
        Map<Long, ImUserDataPo> userMap = getUserMap(memberIds);

        // 构建返回结果
        Map<Long, GroupMemberVo> result = new HashMap<>(members.size());
        for (ImGroupMemberPo member : members) {
            ImUserDataPo user = userMap.get(member.getUserId());
            if (user != null) {
                GroupMemberVo vo = buildGroupMemberVo(member, user);
                result.put(user.getUserId(), vo);
            }
        }
        return result;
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
     * 邀请/创建群组
     *
     * @param dto 邀请信息（已在 Controller 层校验）
     * @return 群组 ID
     */
    @Override
    public String inviteGroup(GroupInviteDto dto) {
        // 创建群聊
        if (IMessageContentType.CREATE_GROUP.getCode().equals(dto.getType())) {
            return createGroup(dto);
        }

        // 邀请入群
        if (IMessageContentType.INVITE_TO_GROUP.getCode().equals(dto.getType())) {
            return inviteToGroup(dto);
        }

        throw new GroupException("无效邀请类型");
    }

    /**
     * 审批群邀请
     *
     * @param dto 审批信息（已在 Controller 层校验）
     * @return 处理结果
     */
    @Override
    public String approveGroupInvite(GroupInviteDto dto) {
        if (dto.getRequestId() != null) {
            return handleInviteRequestApproval(dto);
        }

        // 待处理/已拒绝状态直接返回
        if (IMApproveStatus.PENDING.getCode().equals(dto.getApproveStatus())) {
            return "待处理群聊邀请";
        }
        if (IMApproveStatus.REJECTED.getCode().equals(dto.getApproveStatus())) {
            return "已拒绝群聊邀请";
        }

        // 检查群是否存在及是否允许加入
        ImGroupPo group = groupDomainRepository.queryGroup(dto.getGroupId());
        if (group == null) {
            throw new GroupException("群不存在");
        }
        ImGroupExtPo groupExt = loadGroupExt(dto.getGroupId());
        int joinMode = toBusinessJoinType(groupExt.getJoinType());

        if (ImGroupJoinStatus.BAN.getCode().equals(joinMode)) {
            return "群不允许加入";
        }

        // 需要审批
        if (ImGroupJoinStatus.APPROVE.getCode().equals(joinMode)) {
            sendJoinApprovalRequest(dto.getGroupId(), dto.getInviterId(), dto.getUserId(), group);
            return "已发送入群验证请求，等待审核";
        }

        // 直接加入
        return processDirectJoin(dto.getGroupId(), dto.getUserId(), dto.getInviterId());
    }

    /**
     * 获取群信息
     *
     * @param dto 查询条件（已在 Controller 层校验）
     * @return 群信息
     */
    @Override
    public GroupVo groupInfo(GroupDto dto) {
        ImGroupPo group = Optional.ofNullable(groupDomainRepository.queryGroup(dto.getGroupId()))
                .orElseThrow(() -> new GroupException("群组不存在"));
        return groupViewAssembler.toGroupVo(group);
    }

    /**
     * 更新群信息
     *
     * @param dto 群信息（已在 Controller 层校验）
     * @return 是否成功
     */
    @Override
    public Boolean updateGroupInfo(GroupDto dto) {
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
        return true;
    }

    /**
     * 更新群成员信息
     *
     * @param dto 成员信息（已在 Controller 层校验）
     * @return 是否成功
     */
    @Override
    public Boolean updateGroupMember(GroupMemberDto dto) {
        ImGroupMemberPo member = Optional.ofNullable(groupDomainRepository.findGroupMember(dto.getGroupId(), dto.getUserId()))
                .orElseThrow(() -> new GroupException("用户不在群聊中"));

        ImGroupMemberPo update = new ImGroupMemberPo().setId(member.getId());
        if (StringUtils.hasText(dto.getAlias())) {
            update.setNicknameIngroup(dto.getAlias());
        }

        if (!groupDomainRepository.modifyGroupMember(update)) {
            throw new GroupException("更新群成员信息失败");
        }

        log.info("更新群成员信息成功: groupId={}, userId={}", dto.getGroupId(), dto.getUserId());
        return true;
    }

    // ==================== 私有方法 ====================

    /**
     * 创建群聊
     */
    private String createGroup(GroupInviteDto dto) {
        if (CollectionUtils.isEmpty(dto.getMemberIds())) {
            throw new GroupException("至少需要一个被邀请人");
        }

        Long groupId = leafIdGenerator.nextLong(IdGeneratorConstant.group_id);
        String groupName = "默认群聊" + IdUtils.randomUUID().substring(0, 8);
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        ImGroupPo group = new ImGroupPo()
                .setGroupId(groupId)
                .setOwnerId(dto.getUserId())
                .setGroupType((short) Optional.ofNullable(dto.getGroupType()).orElse(IMGroupType.PRIVATE.getCode()).intValue())
                .setGroupName(StringUtils.hasText(dto.getGroupName()) ? dto.getGroupName() : groupName)
                .setGroupStatus((short) 1)
                .setMemberCount(dto.getMemberIds().size() + 1);
        if (!Boolean.TRUE.equals(groupDomainRepository.createGroup(group))) {
            throw new GroupException("群信息创建失败");
        }
        if (!Boolean.TRUE.equals(groupDomainRepository.createGroupExt(defaultGroupExt(groupId)
                .setJoinType(toSchemaJoinType(dto.getType()))))) {
            throw new GroupException("群扩展配置创建失败");
        }

        // 创建成员列表（包含群主）
        List<ImGroupMemberPo> members = new ArrayList<>();
        members.add(buildMemberPo(groupId, dto.getUserId(), IMemberStatus.GROUP_OWNER, now));
        dto.getMemberIds().forEach(id -> members.add(buildMemberPo(groupId, id, IMemberStatus.NORMAL, now)));

        // 批量插入成员
        if (!Boolean.TRUE.equals(groupDomainRepository.createGroupMembersBatch(members))) {
            throw new GroupException("群成员创建失败");
        }
        refreshGroupMemberCount(groupId);

        // 异步生成群头像
        generateGroupAvatar(groupId);

        // 发送欢迎消息
        groupDomainRepository.sendGroupMessage(buildSystemMessage(groupId, "已加入群聊,请尽情聊天吧"));

        log.info("创建群聊成功: groupId={}, ownerId={}", groupId, dto.getUserId());
        return String.valueOf(groupId);
    }

    /**
     * 邀请入群
     */
    private String inviteToGroup(GroupInviteDto dto) {
        Long groupId = dto.getGroupId() != null ? dto.getGroupId() : leafIdGenerator.nextLong(IdGeneratorConstant.group_id);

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
            List<Long> newInvitees = inviteeIds.stream()
                    .filter(id -> !existingIds.contains(id))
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
    public void generateGroupAvatar(Long groupId) {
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
            log.error("生成群头像失败: groupId={}", groupId, e);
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
    private GroupMemberVo buildGroupMemberVo(ImGroupMemberPo member, ImUserDataPo user) {
        GroupMemberVo vo = groupMemberBeanMapper.toGroupMemberVo(member);
        vo.setName(user.getNickname());
        vo.setAvatar(user.getAvatar());
        vo.setGender(user.getGender() == null ? null : user.getGender().intValue());
        vo.setLocation(user.getLocation());
        vo.setSelfSignature(user.getSelfSignature());
        vo.setBirthDay(user.getBirthday() == null ? null : user.getBirthday().toString());
        vo.setRole(toBusinessRole(member.getGroupRole()));
        vo.setMute(Boolean.TRUE.equals(isMuted(member)) ? IMStatus.NO.getCode() : IMStatus.YES.getCode());
        vo.setAlias(member.getNicknameIngroup());
        vo.setJoinType(member.getJoinSource());
        return vo;
    }

    /**
     * 构建成员 PO
     */
    private ImGroupMemberPo buildMemberPo(Long groupId, Long memberId, IMemberStatus role, LocalDateTime joinTime) {
        return ImGroupMemberPo.builder()
                .id(leafIdGenerator.nextLong(IdGeneratorConstant.group_member_id))
                .groupId(groupId)
                .userId(memberId)
                .groupRole(toSchemaGroupRole(role))
                .memberStatus(MEMBER_STATUS_NORMAL)
                .isVirtual(SWITCH_ON)
                .joinTime(joinTime)
                .isAllowMute(SWITCH_ON)
                .isAllowImage(SWITCH_ON)
                .isAllowVoice(SWITCH_ON)
                .memberSort(leafIdGenerator.nextLong(IdGeneratorConstant.group_member_sort_id))
                .build();
    }

    /**
     * 处理基于申请单的群邀请审批。
     */
    private String handleInviteRequestApproval(GroupInviteDto dto) {
        ImGroupInviteRequestPo request = Optional.ofNullable(groupDomainRepository.findInviteRequest(dto.getRequestId()))
                .orElseThrow(() -> new GroupException("群申请不存在"));
        if (request.getStatus() != null && !IMApproveStatus.PENDING.getCode().equals(request.getStatus().intValue())) {
            return "群申请已处理";
        }

        if (IMApproveStatus.REJECTED.getCode().equals(dto.getApproveStatus())) {
            ImGroupInviteRequestPo rejectUpdate = new ImGroupInviteRequestPo()
                    .setId(request.getId())
                    .setStatus(dto.getApproveStatus().shortValue())
                    .setOperatorId(dto.getUserId())
                    .setHandleTime(LocalDateTime.now(ZoneOffset.UTC));
            if (!Boolean.TRUE.equals(groupDomainRepository.modifyInviteRequest(rejectUpdate))) {
                throw new GroupException("更新群申请状态失败");
            }
            return "已拒绝群聊邀请";
        }

        String result = processDirectJoin(request.getGroupId(), request.getApplyUserId(), dto.getUserId());
        ImGroupInviteRequestPo approveUpdate = new ImGroupInviteRequestPo()
                .setId(request.getId())
                .setStatus(dto.getApproveStatus().shortValue())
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
        return groupInviteBeanMapper.toPendingInviteRequestInternal(groupId, inviteeId, message, verifierId, expireTime)
                .setId(leafIdGenerator.nextLong(IdGeneratorConstant.group_invite_id))
                .setApplyId(leafIdGenerator.nextLong(IdGeneratorConstant.group_invite_id));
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
    public void sendBatchInviteMessages(Long inviterId, List<ImGroupInviteRequestPo> requests, ImGroupPo group) {
        ImUserDataPo inviterInfo = groupDomainRepository.findUser(inviterId);
        for (ImGroupInviteRequestPo request : requests) {
            IMSingleMessage msg = IMSingleMessage.builder()
                    .messageTempId(leafIdGenerator.nextString(IdGeneratorConstant.private_message_id))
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
            groupDomainRepository.sendSingleMessage(msg);
        }
    }

    /**
     * 发送入群通知
     */
    public void sendJoinNotification(Long groupId, Long inviterId, Long userId) {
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
            IMSingleMessage msg = IMSingleMessage.builder()
                    .messageTempId(leafIdGenerator.nextString(IdGeneratorConstant.private_message_id))
                    .fromId(String.valueOf(inviterId))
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
            groupDomainRepository.sendSingleMessage(msg);
        }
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
                    .setBeOwnerTime(null);
            if (!groupDomainRepository.modifyGroupMember(oldOwnerUpdate)) {
                throw new GroupException("更新原群主角色失败");
            }

            // 更新新群主
            ImGroupMemberPo newOwnerUpdate = new ImGroupMemberPo()
                    .setId(newOwner.getId())
                    .setGroupRole(GROUP_ROLE_OWNER)
                    .setBeOwnerTime(LocalDateTime.now(ZoneOffset.UTC));
            if (!groupDomainRepository.modifyGroupMember(newOwnerUpdate)) {
                // 回滚原群主角色
                groupDomainRepository.modifyGroupMember(new ImGroupMemberPo()
                        .setId(currentOwner.getId())
                        .setGroupRole(GROUP_ROLE_OWNER)
                        .setBeOwnerTime(LocalDateTime.now(ZoneOffset.UTC)));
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
                    .setJoinType(toSchemaJoinType(dto.getApplyJoinType()));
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
                    .setMuteAll(isMuteAll ? SWITCH_ON : SWITCH_OFF)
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
     * 发送系统通知消息（纯文本形式，兼容旧逻辑）
     */
    private void sendSystemNotification(Long groupId, Long operatorId, Long targetId, String action) {
        ImUserDataPo operator = groupDomainRepository.findUser(operatorId);
        ImUserDataPo target = groupDomainRepository.findUser(targetId);
        String operatorName = operator != null ? operator.getNickname() : String.valueOf(operatorId);
        String targetName = target != null ? target.getNickname() : String.valueOf(targetId);
        String message = "\"" + operatorName + "\" 将 \"" + targetName + "\" " + action;
        groupDomainRepository.sendGroupMessage(buildSystemMessage(groupId, message));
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
                .setMuteAll(SWITCH_OFF)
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
     * 业务层入群方式转为 schema 编码。
     */
    private Short toSchemaJoinType(Integer businessJoinType) {
        if (businessJoinType == null) {
            return (short) 1;
        }
        return switch (businessJoinType) {
            case 1 -> (short) 2;
            case 0 -> (short) 3;
            default -> (short) 1;
        };
    }

    /**
     * schema 入群方式转为业务层编码。
     */
    private Integer toBusinessJoinType(Short schemaJoinType) {
        if (schemaJoinType == null) {
            return ImGroupJoinStatus.FREE.getCode();
        }
        return switch (schemaJoinType) {
            case 2 -> ImGroupJoinStatus.APPROVE.getCode();
            case 3 -> ImGroupJoinStatus.BAN.getCode();
            default -> ImGroupJoinStatus.FREE.getCode();
        };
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
                    .setId(leafIdGenerator.nextLong(IdGeneratorConstant.group_notice_id))
                    .setGroupId(groupId)
                    .setGroupNotice(noticeContent)
                    .setIsTop(SWITCH_ON)
                    .setPublisherId(publisherId)
                    .setNoticeVersion(nextNoticeVersion)));
        } else {
            success = Boolean.TRUE.equals(groupDomainRepository.modifyGroupNotice(new ImGroupNoticePo()
                    .setId(topNotice.getId())
                    .setGroupNotice(noticeContent)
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
