package com.xy.lucky.business.service.impl;

import com.xy.lucky.business.api.dto.group.*;
import com.xy.lucky.business.api.vo.common.BooleanResultVo;
import com.xy.lucky.business.api.vo.group.*;
import com.xy.lucky.business.common.LockExecutor;
import com.xy.lucky.business.config.BusinessRpcClients;
import com.xy.lucky.business.config.SystemRuntimeConfigReader;
import com.xy.lucky.business.domain.mapper.GroupMapper;
import com.xy.lucky.business.exception.GroupException;
import com.xy.lucky.business.notification.NotificationCenter;
import com.xy.lucky.business.notification.NotificationEvent;
import com.xy.lucky.business.notification.NotificationEventType;
import com.xy.lucky.business.repository.friendship.FriendshipRelationRepository;
import com.xy.lucky.business.repository.group.GroupDomainRepository;
import com.xy.lucky.business.risk.BusinessRiskGuard;
import com.xy.lucky.business.service.GroupMemberPolicyEvictor;
import com.xy.lucky.business.service.GroupService;
import com.xy.lucky.business.service.GroupViewAssembler;
import com.xy.lucky.business.service.MuteService;
import com.xy.lucky.core.enums.*;
import com.xy.lucky.core.model.IMGroupAction;
import com.xy.lucky.core.model.IMGroupMessage;
import com.xy.lucky.core.model.IMSingleMessage;
import com.xy.lucky.core.model.IMessage;
import com.xy.lucky.domain.po.*;
import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.rpc.api.oss.vo.FileVo;
import com.xy.lucky.rpc.api.risk.enums.RiskScene;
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
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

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
    private static final String CONFIG_GROUP_MAX_MEMBERS = "im.group.max-members";
    private static final int DEFAULT_GROUP_MAX_MEMBERS = 500;
    /** 群状态 -1=已删除（见 ImGroupPo.groupStatus）。 */
    private static final short GROUP_STATUS_DELETED = -1;
    /**
     * 「入群申请」行的申请理由标记：申请单表没有 inviter/type 列，无法区分「他人邀请我」与「我申请入群」，
     * 现以 sendJoinApprovalRequest 固定写入的理由做最小区分（见 {@link #isJoinApplication}）。
     */
    private static final String JOIN_APPLY_REASON = "入群申请";

    /** 分布式锁前缀 */
    private static final String LOCK_PREFIX = "lock:group:";

    /** 群头像生成工具 */
    private final GroupHeadImageUtils groupHeadImageUtils = new GroupHeadImageUtils();

    /**
     * 群头像异步生成线程池：把慢 I/O（成员查询、头像下载、九宫格合成、OSS 上传）移出请求/锁线程。
     * 避免阻塞加群/退群/建群操作，更杜绝请求线程被中断时把中断带进 Dubbo 调用（queryListByIds
     * 报 "Interrupted unexpectedly" 且 4 次重试全失败）。daemon 线程、队列满丢弃（头像为尽力而为）。
     */
    private final ExecutorService groupAvatarExecutor = new ThreadPoolExecutor(
            1, 2, 60L, TimeUnit.SECONDS,
            new LinkedBlockingQueue<>(256),
            runnable -> {
                Thread thread = new Thread(runnable, "group-avatar-gen");
                thread.setDaemon(true);
                return thread;
            },
            new ThreadPoolExecutor.DiscardPolicy());

    private final GroupDomainRepository groupDomainRepository;

    /** 跨域只读：群成员要显示「我给他起的好友备注」（好友备注 > 群昵称 > 用户昵称）。 */
    private final FriendshipRelationRepository friendshipRelationRepository;
    private final BusinessRpcClients businessRpcClients;

    private final LockExecutor lockExecutor;

    private final MuteService muteService;

    private final NotificationCenter notificationCenter;

    private final GroupViewAssembler groupViewAssembler;

    private final GroupMapper groupMapper;
    private final SystemRuntimeConfigReader systemRuntimeConfigReader;
    private final BusinessRiskGuard businessRiskGuard;
    private final GroupMemberPolicyEvictor groupMemberPolicyEvictor;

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
        // 「我给他起的备注」逐个请求者不同，故按 dto.userId 一次批量取，绝不能跨请求者缓存复用
        Map<Long, String> friendRemarks = getFriendRemarks(dto.getUserId(), memberIds);
        // 禁言标记与发送鉴权同源（读 Redis）：定时禁言到期即自动解除展示，不残留 DB is_allow_mute
        Set<String> mutedUserIds = muteService.mutedUsersInGroup(
                String.valueOf(dto.getGroupId()),
                memberIds.stream().map(String::valueOf).toList());

        Map<Long, GroupMemberItemVo> result = new HashMap<>(members.size());
        for (ImGroupMemberPo member : members) {
            if (member.getUserId() == null) {
                continue;
            }
            ImUserDataPo user = userMap.get(member.getUserId());
            boolean muted = mutedUserIds.contains(String.valueOf(member.getUserId()));
            GroupMemberItemVo vo = user != null
                    ? buildGroupMemberVo(member, user, muted)
                    : buildGroupMemberVoWithoutProfile(member, muted);
            vo.setFriendRemark(friendRemarks.get(member.getUserId()));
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
                throw new GroupException(ResultCode.GROUP_MEMBER_NOT_IN, "用户不在群聊中");
            }
            if (isOwner(member)) {
                throw new GroupException(ResultCode.GROUP_OWNER_CANNOT_QUIT, "群主不可退出群聊");
            }

            boolean success = Boolean.TRUE.equals(groupDomainRepository.removeGroupMemberByPk(member.getId()));
            if (success) {
                sendGroupOperationWithTarget(dto.getGroupId(), IMessageContentType.LEAVE_GROUP,
                        dto.getUserId(), dto.getUserId(), "退出群聊");
                muteService.unmuteUserInGroup(String.valueOf(dto.getGroupId()), String.valueOf(dto.getUserId()));
                groupMemberPolicyEvictor.evictMember(dto.getGroupId(), dto.getUserId());
                refreshGroupMemberCount(dto.getGroupId());
                generateGroupAvatar(dto.getGroupId());
                // 剩余成员由上面的可靠 1005 LEAVE_GROUP 就地更新，无需再发 903 广播（单轨）
                notifyGroupMemberRemoved(dto.getGroupId(), dto.getUserId(), dto.getUserId());
                log.info("退出群聊成功: event=business.group action=quit status=success groupId={} userId={}",
                        dto.getGroupId(), dto.getUserId());
            }
        });
    }

    /**
     * 创建群聊
     */
    @Override
    public GroupTextResultVo createGroup(GroupCreateDto dto) {
        if (CollectionUtils.isEmpty(dto.getMemberIds())) {
            throw new GroupException(ResultCode.PARAM_ERROR, "至少需要一个被邀请人");
        }
        List<Long> inviteMemberIds = dto.getMemberIds().stream()
                .filter(Objects::nonNull)
                .filter(id -> !Objects.equals(id, dto.getUserId()))
                .collect(Collectors.collectingAndThen(Collectors.toCollection(LinkedHashSet::new), ArrayList::new));
        if (CollectionUtils.isEmpty(inviteMemberIds)) {
            throw new GroupException(ResultCode.PARAM_ERROR, "至少需要一个被邀请人");
        }
        businessRiskGuard.check(
                RiskScene.GROUP_CREATE,
                dto.getUserId(),
                null,
                Map.of("memberCount", String.valueOf(inviteMemberIds.size())));
        ensureCreateGroupCapacity(inviteMemberIds.size() + 1);

        Long groupId = businessRpcClients.getBizIdService().nextGroupId();
        String groupName = "默认群聊-" + IdUtils.randomUUID().substring(0, 8);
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
                throw new GroupException(ResultCode.GROUP_OPERATION_FAILED, "群信息创建失败");
            }
            if (!Boolean.TRUE.equals(groupDomainRepository.createGroupExt(defaultGroupExt(groupId)
                    .setJoinType(GroupViewAssembler.toSchemaJoinType(ImGroupJoinStatus.APPROVE.getCode()))))) {
                throw new GroupException(ResultCode.GROUP_OPERATION_FAILED, "群扩展配置创建失败");
            }

            List<ImGroupMemberPo> members = new ArrayList<>();
            members.add(buildMemberPo(groupId, dto.getUserId(), IMemberStatus.GROUP_OWNER, now));
            inviteMemberIds.forEach(id -> members.add(buildMemberPo(groupId, id, IMemberStatus.NORMAL, now)));

            if (!Boolean.TRUE.equals(groupDomainRepository.createGroupMembersBatch(members))) {
                throw new GroupException(ResultCode.GROUP_OPERATION_FAILED, "群成员创建失败");
            }
            refreshGroupMemberCount(groupId);

            generateGroupAvatar(groupId);
            groupDomainRepository.sendGroupMessage(buildTipMessage(groupId, dto.getUserId(), "已加入群聊,请尽情聊天吧"));
            notifyGroupMembers(groupId, NotificationEventType.GROUP_CREATED, dto.getUserId(), null,
                    Map.of("memberIds", members.stream().map(ImGroupMemberPo::getUserId).toList()));

            log.info("群聊创建成功: event=business.group action=create status=success groupId={} ownerId={} memberCount={}",
                    groupId, dto.getUserId(), members.size());
            return groupMapper.toTextResult(String.valueOf(groupId));
        } catch (RuntimeException ex) {
            compensateFailedGroupCreate(groupId, ex);
            throw ex;
        }
    }

    private void compensateFailedGroupCreate(Long groupId, RuntimeException cause) {
        log.warn("群聊创建失败开始补偿: event=business.group action=create-compensate status=started groupId={} reason={}",
                groupId, cause.getMessage());
        try {
            groupDomainRepository.removeGroupMembersByGroup(groupId);
        } catch (Exception e) {
            log.warn("群聊创建补偿删除成员失败: event=business.group action=compensate-members status=failed groupId={}",
                    groupId, e);
        }
        try {
            groupDomainRepository.removeGroupExt(groupId);
        } catch (Exception e) {
            log.warn("群聊创建补偿删除扩展失败: event=business.group action=compensate-ext status=failed groupId={}",
                    groupId, e);
        }
        try {
            groupDomainRepository.removeGroup(groupId);
        } catch (Exception e) {
            log.warn("群聊创建补偿删除群失败: event=business.group action=compensate-group status=failed groupId={}",
                    groupId, e);
        }
        // 跨服务 RPC 无本地事务，失败时依赖补偿清理兜底。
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
            throw new GroupException(ResultCode.GROUP_NOT_FOUND, "群不存在");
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
        ImGroupMemberPo self = validateGroupMembership(dto.getGroupId(), dto.getUserId());
        ImGroupPo group = Optional.ofNullable(groupDomainRepository.queryGroup(dto.getGroupId()))
                .orElseThrow(() -> new GroupException(ResultCode.GROUP_NOT_FOUND, "群组不存在"));
        // 群备注私有：只回填「请求者自己」那一行的备注，成员行已在membership校验时取到，不额外查库
        return groupViewAssembler.toGroupDetailVo(group).setRemark(self.getRemark());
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
                .orElseThrow(() -> new GroupException(ResultCode.GROUP_NOT_FOUND, "群组不存在"));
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
            throw new GroupException(ResultCode.GROUP_OPERATION_FAILED, "更新群信息失败");
        }
        if (StringUtils.hasText(dto.getNotification())) {
            upsertTopNotice(dto.getGroupId(), dto.getUserId(), dto.getNotification());
        }
        Map<String, Object> extra = new HashMap<>();
        if (StringUtils.hasText(dto.getGroupName())) {
            extra.put("groupName", dto.getGroupName());
        }
        if (StringUtils.hasText(dto.getAvatar())) {
            extra.put("groupAvatar", dto.getAvatar());
        }
        if (StringUtils.hasText(dto.getIntroduction())) {
            extra.put("introduction", dto.getIntroduction());
        }
        if (StringUtils.hasText(dto.getNotification())) {
            extra.put("announcement", dto.getNotification());
        }
        notifyGroupMembers(dto.getGroupId(), NotificationEventType.GROUP_INFO_UPDATED, dto.getUserId(), null, extra);

        log.info("群资料更新成功: event=business.group action=update-info status=success groupId={} operatorId={} fieldCount={}",
                dto.getGroupId(), dto.getUserId(), extra.size());
        return groupMapper.toBooleanResult(true);
    }

    /**
     * 更新群成员自己的群内昵称 / 群备注——任何成员都能改自己这一份，无需管理员权限
     * （与「改群名称」相对：那是全群共享的资料，见 {@link #updateGroupInfo}，仅群主/管理员可改）。
     *
     * <p>两个字段性质不同，通知方式也不同：
     * <ul>
     *   <li>群内昵称（nickname_ingroup）——<b>公开</b>，全群可见；</li>
     *   <li>群备注（remark）——<b>私有</b>，每人一份、只有本人可见，故只同步本人多端，
     *       绝不能走全群扇出。</li>
     * </ul>
     *
     * <p>PATCH 语义：字段为 null 表示本次不改，传空白表示清空该字段。
     *
     * @param dto 成员信息（已在 Controller 层校验）
     * @return 是否成功
     */
    @Override
    public BooleanResultVo updateGroupMember(GroupMemberDto dto) {
        // 退群/被踢走 deleted 逻辑删除（@TableLogic 自动过滤），queryOne 只会返回在群成员；
        // isNormalMember 校验是对「未来若改用 member_status 做软删」的前置防御（当前 member_status 为退化字段，恒为 1）。
        validateGroupMembership(dto.getGroupId(), dto.getUserId());

        boolean touchNickname = dto.getGroupNickname() != null;
        boolean touchRemark = dto.getRemark() != null;
        if (!touchNickname && !touchRemark) {
            // 两个字段都没传：不产生一次空 UPDATE，也不广播（幂等空操作）
            return groupMapper.toBooleanResult(true);
        }

        // 走 updateMemberProfile 而非 modifyGroupMember：后者按非空合并，「清空昵称/备注」会被静默丢弃
        if (!groupDomainRepository.updateGroupMemberProfile(
                dto.getGroupId(), dto.getUserId(), dto.getGroupNickname(), dto.getRemark())) {
            throw new GroupException(ResultCode.GROUP_OPERATION_FAILED, "更新群成员信息失败");
        }

        // 两个字段性质不同，通知也必须分开走：昵称公开 → 全群广播；备注私有 → 只给本人多端。
        if (touchNickname) {
            broadcastNicknameUpdated(dto.getGroupId(), dto.getUserId(), dto.getGroupNickname());
        }
        if (touchRemark) {
            notifyGroupRemarkUpdated(dto.getGroupId(), dto.getUserId(), dto.getRemark());
        }

        log.info("群成员资料更新成功: event=business.group action=update-member-profile status=success groupId={} userId={} nicknameChanged={} remarkChanged={}",
                dto.getGroupId(), dto.getUserId(), touchNickname, touchRemark);
        return groupMapper.toBooleanResult(true);
    }

    /**
     * 群内昵称是全群可见的公开字段，故全群广播；但**不经 1005**：1005 会落库成一条真实群消息、
     * 占会话 sequence，还经 updateChatView 顶掉会话摘要并给每个接收方未读 +1——
     * 「别人改了个昵称」不该让群冒红点、点进去又没有新消息。此即双轨约定里「1005 无法覆盖」的情形，
     * 故走业务通知轨：不产生消息、不占 sequence、不动未读。
     *
     * <p>复用既有 group.member.updated 词汇——三端本就按 group.member.* 前缀刷成员列表，无需新契约。
     * 代价是收到后重拉成员列表（而非就地打补丁），换取聊天界面干净。
     *
     * <p>只带昵称——<b>群备注是私有的，绝不能进这条全群扇出</b>。
     */
    private void broadcastNicknameUpdated(Long groupId, Long userId, String nickname) {
        String normalized = StringUtils.hasText(nickname) ? nickname.trim() : "";
        try {
            notificationCenter.notifyGroupMembers(groupId, NotificationEventType.GROUP_MEMBER_UPDATED,
                    userId, userId,
                    // 带上新值，客户端可先就地更新再按需重拉；空串 = 已清空、回退显示用户昵称
                    Map.of("userId", String.valueOf(userId), "nickname", normalized));
        } catch (Exception e) {
            // 广播失败不影响昵称本身，最终一致由下次拉取成员列表兜底（与备注广播同处理）
            log.warn("群昵称同步通知失败: event=business.group action=notify-nickname-updated status=degraded groupId={} userId={} reason={}",
                    groupId, userId, e.getMessage());
        }
    }

    /**
     * 群备注变更只广播给本人多端：备注私有，其他群成员既看不到也不应感知，
     * 故不能走 1005 全群扇出（与 FRIEND_REMARK_UPDATED 同理）。
     */
    private void notifyGroupRemarkUpdated(Long groupId, Long userId, String remark) {
        String normalized = StringUtils.hasText(remark) ? remark.trim() : "";
        try {
            notificationCenter.notify(String.valueOf(userId),
                    NotificationEvent.of(NotificationEventType.GROUP_REMARK_UPDATED)
                            .requestId(groupId + ":" + userId + ":" + System.currentTimeMillis())
                            .entity("group_member", groupId + ":" + userId)
                            .actor(userId)
                            .target(userId)
                            .attribute("groupId", groupId)
                            // 携带新值，其余端可就地更新；清空时下发空串以示「已无备注」
                            .attribute("remark", normalized)
                            .build());
        } catch (Exception e) {
            // 广播失败不影响备注本身，最终一致由下次拉取群资料兜底
            log.warn("群备注同步通知失败: event=business.group action=notify-remark-updated status=degraded groupId={} userId={} reason={}",
                    groupId, userId, e.getMessage());
        }
    }

    // ==================== 私有方法 ====================

    /**
     * 邀请入群（已有群）
     */
    private String inviteToGroup(GroupInviteMembersDto dto) {
        Long groupId = dto.getGroupId();
        businessRiskGuard.check(
                RiskScene.GROUP_INVITE,
                dto.getUserId(),
                "group:" + groupId,
                Map.of("memberCount", String.valueOf(dto.getMemberIds().size())));

        // 按群加锁（非按邀请人）：existingIds/pendingApplicantIds 快照与后续直接入群写入必须在同一临界区，
        // 否则两个不同邀请人并发拉同一新人时锁不互斥，会撞 (group_id,user_id) 唯一索引偶发邀请失败。
        String lockKey = LOCK_PREFIX + "invite:" + groupId;
        return lockExecutor.execute(lockKey, () -> {
            ImGroupPo group = Optional.ofNullable(groupDomainRepository.queryGroup(groupId))
                    .orElseThrow(() -> new GroupException(ResultCode.GROUP_NOT_FOUND, "群不存在"));
            // 获取现有成员
            List<ImGroupMemberPo> existingMembers = groupDomainRepository.listGroupMembers(groupId);
            Set<Long> existingIds = existingMembers.stream()
                    .map(ImGroupMemberPo::getUserId)
                    .collect(Collectors.toSet());

            // 验证邀请者是否在群中
            if (!existingIds.contains(dto.getUserId())) {
                throw new GroupException(ResultCode.GROUP_MEMBER_NOT_IN, "用户不在该群组中，不可邀请新成员");
            }

            List<Long> inviteeIds = normalizeInviteeIds(dto.getMemberIds(), dto.getUserId(), existingIds);
            Set<Long> pendingApplicantIds = groupDomainRepository
                    .listInviteRequests(groupId, IMApproveStatus.PENDING.getCode().shortValue())
                    .stream()
                    .map(ImGroupInviteRequestPo::getApplyUserId)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toSet());

            List<Long> newInvitees = inviteeIds.stream()
                    .filter(id -> !pendingApplicantIds.contains(id))
                    .toList();

            if (newInvitees.isEmpty()) {
                return String.valueOf(groupId);
            }
            ensureGroupCapacity(groupId, existingMembers.size(), newInvitees.size());

            int joinMode = GroupViewAssembler.toBusinessJoinType(loadGroupExt(groupId).getJoinType());
            if (ImGroupJoinStatus.FREE.getCode().equals(joinMode)) {
                return directAddInvitees(group, dto.getUserId(), newInvitees);
            }
            if (ImGroupJoinStatus.BAN.getCode().equals(joinMode) && !isAdminRole(groupDomainRepository.findGroupMember(groupId, dto.getUserId()))) {
                throw new GroupException(ResultCode.GROUP_PERMISSION_DENIED, "群已关闭普通成员邀请");
            }
            if (ImGroupJoinStatus.BAN.getCode().equals(joinMode)) {
                return directAddInvitees(group, dto.getUserId(), newInvitees);
            }

            // 创建邀请请求
            LocalDateTime expireTime = LocalDateTime.now(ZoneOffset.UTC).plusDays(7);
            Long verifierId = Optional.ofNullable(group)
                    .map(ImGroupPo::getOwnerId)
                    .orElse(dto.getUserId());

            List<ImGroupInviteRequestPo> requests = newInvitees.stream()
                    .map(toId -> buildInviteRequest(groupId, toId, verifierId, dto.getMessage(), expireTime))
                    .toList();

            if (!Boolean.TRUE.equals(groupDomainRepository.createInviteRequestsBatch(requests))) {
                throw new GroupException(ResultCode.GROUP_OPERATION_FAILED, "保存邀请请求失败");
            }

            sendBatchInviteMessages(dto.getUserId(), requests, group);

            log.info("群邀请发送成功: event=business.group action=invite status=success groupId={} inviterId={} inviteeCount={}",
                    groupId, dto.getUserId(), newInvitees.size());
            return String.valueOf(groupId);
        });
    }

    private List<Long> normalizeInviteeIds(List<Long> memberIds, Long inviterId, Set<Long> existingIds) {
        return Optional.ofNullable(memberIds)
                .orElseGet(Collections::emptyList)
                .stream()
                .filter(Objects::nonNull)
                .filter(id -> !Objects.equals(id, inviterId))
                .filter(id -> !existingIds.contains(id))
                .collect(Collectors.collectingAndThen(Collectors.toCollection(LinkedHashSet::new), ArrayList::new));
    }

    private String directAddInvitees(ImGroupPo group, Long inviterId, List<Long> inviteeIds) {
        Long groupId = group.getGroupId();
        ensureGroupCapacity(groupId, inviteeIds.size());
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        List<ImGroupMemberPo> members = inviteeIds.stream()
                .map(id -> buildMemberPo(groupId, id, IMemberStatus.NORMAL, now))
                .toList();
        if (!Boolean.TRUE.equals(groupDomainRepository.createGroupMembersBatch(members))) {
            throw new GroupException(ResultCode.GROUP_OPERATION_FAILED, "邀请成员入群失败");
        }

        refreshGroupMemberCount(groupId);
        if (Optional.ofNullable(groupDomainRepository.countGroupMembers(groupId)).orElse(0L) < 10) {
            generateGroupAvatar(groupId);
        }
        // 邀请人 + 全部新成员一次批量取资料，替代每人 2 次 findUser
        List<Long> userIds = new ArrayList<>(inviteeIds);
        userIds.add(inviterId);
        Map<Long, ImUserDataPo> userMap = getUserMap(userIds);
        String inviterName = displayName(userMap.get(inviterId), inviterId);
        for (Long inviteeId : inviteeIds) {
            sendJoinNotification(groupId, inviterId, inviterName, displayName(userMap.get(inviteeId), inviteeId));
        }
        notifyGroupMembers(groupId, NotificationEventType.GROUP_MEMBERS_ADDED, inviterId, null,
                Map.of("memberIds", inviteeIds));
        log.info("群成员直接加入成功: event=business.group action=direct-add-members status=success groupId={} inviterId={} inviteeCount={}",
                groupId, inviterId, inviteeIds.size());
        return String.valueOf(groupId);
    }

    /**
     * 直接加入群聊
     */
    private String processDirectJoin(Long groupId, Long userId, Long inviterId) {
        String lockKey = LOCK_PREFIX + "join:" + groupId + ":" + userId;
        return lockExecutor.execute(lockKey, () -> {
            requireActiveGroup(groupId); // 群已解散/不存在时不得再写入成员行（否则产生无主成员）
            return Optional.ofNullable(groupDomainRepository.findGroupMember(groupId, userId))
                    .filter(this::isNormalMember)
                    .map(m -> "用户已加入群聊")
                    .orElseGet(() -> {
                        ensureGroupCapacity(groupId, 1);
                        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
                        ImGroupMemberPo newMember = buildMemberPo(groupId, userId, IMemberStatus.NORMAL, now);
                        if (!Boolean.TRUE.equals(groupDomainRepository.createGroupMembersBatch(List.of(newMember)))) {
                            throw new GroupException(ResultCode.GROUP_OPERATION_FAILED, "加入群聊失败");
                        }

                        updateGroupInfoAndNotify(groupId, inviterId, userId);

                        log.info("用户加入群聊成功: event=business.group action=join status=success groupId={} userId={} inviterId={}",
                                groupId, userId, inviterId);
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
    /** 九宫格群头像最多容纳的成员数；超过则不再合成（保留现有/默认头像）。 */
    private static final int GROUP_AVATAR_MAX_MEMBERS = 9;

    /**
     * 触发群头像重建（异步、尽力而为）。同步返回，不阻塞调用方（加群/退群/建群等）。
     */
    private void generateGroupAvatar(Long groupId) {
        if (groupId == null) {
            return;
        }
        groupAvatarExecutor.execute(() -> {
            try {
                doGenerateGroupAvatar(groupId);
            } catch (Exception e) {
                log.warn("异步生成群头像失败: event=business.group action=generate-avatar status=failed groupId={}",
                        groupId, e);
            } finally {
                // 清除可能残留的中断标记，避免污染线程池后续任务
                Thread.interrupted();
            }
        });
    }

    private void doGenerateGroupAvatar(Long groupId) {
        File headFile = null;
        try {
            List<ImGroupMemberPo> members = groupDomainRepository.listGroupMembers(groupId);
            // 大于 9 人不再生成九宫格群头像（九宫格最多 9 格，多了无意义）
            if (members.size() > GROUP_AVATAR_MAX_MEMBERS) {
                return;
            }
            List<Long> memberIds = members.stream()
                    .map(ImGroupMemberPo::getUserId)
                    .filter(Objects::nonNull)
                    .distinct()
                    .limit(GROUP_AVATAR_MAX_MEMBERS)
                    .toList();
            Map<Long, ImUserDataPo> userMap = getUserMap(memberIds);
            // 按成员顺序取头像，保证九宫格顺序稳定（getUserMap 返回 HashMap，values() 顺序不确定）
            List<String> avatars = memberIds.stream()
                    .map(userMap::get)
                    .filter(Objects::nonNull)
                    .map(ImUserDataPo::getAvatar)
                    .filter(StringUtils::hasText)
                    .toList();
            if (avatars.isEmpty()) {
                return;
            }
            headFile = groupHeadImageUtils.getCombinationOfhead(avatars, "defaultGroupHead" + groupId);
            if (headFile == null || !headFile.exists()) {
                log.warn("群头像合成未生成文件: event=business.group action=compose-avatar status=failed groupId={}", groupId);
                return;
            }
            try (InputStream fileInputStream = new FileInputStream(headFile)) {
                FileVo fileVo = groupDomainRepository.uploadGroupAvatarFile("group-" + groupId + ".png", "image/png", fileInputStream.readAllBytes());
                Optional.ofNullable(fileVo)
                        .map(FileVo::getPath)
                        .filter(StringUtils::hasText)
                        .ifPresent(path -> groupDomainRepository.modifyGroup(new ImGroupPo().setGroupId(groupId).setGroupAvatar(path)));
            }
        } catch (Exception e) {
            log.warn("群头像生成失败: event=business.group action=generate-avatar status=failed groupId={}", groupId, e);
        } finally {
            // 清理临时文件，避免磁盘泄漏
            if (headFile != null && headFile.exists()) {
                if (!headFile.delete()) {
                    log.warn("临时群头像文件删除失败: event=business.group action=delete-temp-avatar status=failed groupId={} fileName={}",
                            groupId, headFile.getName());
                }
            }
        }
    }

    // ==================== 辅助方法 ====================

    /**
     * 取「请求者 → 各成员」的好友备注（私有：只是 ownerId 本人那一份）。
     *
     * <p>返回的行即有效好友：删好友走逻辑删除（{@code deleted=true}），已被 MyBatis-Plus 自动过滤，
     * 故不必再筛关系状态（{@code relation_status} 全库只写过 1，是退化字段）。
     * 非好友/未设备注的成员不会出现在结果里，取到 null 即「没有备注」。
     */
    private Map<Long, String> getFriendRemarks(Long ownerId, List<Long> memberIds) {
        if (ownerId == null || CollectionUtils.isEmpty(memberIds)) {
            return Collections.emptyMap();
        }
        return Optional.ofNullable(friendshipRelationRepository.listFriendshipsByIds(ownerId, memberIds))
                .orElseGet(Collections::emptyList)
                .stream()
                .filter(Objects::nonNull)
                .filter(f -> f.getFriendId() != null && StringUtils.hasText(f.getRemark()))
                .collect(Collectors.toMap(ImFriendshipPo::getFriendId, ImFriendshipPo::getRemark, (a, b) -> a));
    }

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
    private GroupMemberItemVo buildGroupMemberVo(ImGroupMemberPo member, ImUserDataPo user, boolean muted) {
        Integer mute = muted ? IMStatus.NO.getCode() : IMStatus.YES.getCode();
        return groupMapper.toMemberItem(member, user, mute);
    }

    /**
     * 用户资料缺失时仍返回群成员，避免客户端显示「未知用户」。
     */
    private GroupMemberItemVo buildGroupMemberVoWithoutProfile(ImGroupMemberPo member, boolean muted) {
        Integer mute = muted ? IMStatus.NO.getCode() : IMStatus.YES.getCode();
        String groupNickname = member.getGroupNickname();
        String displayName = (groupNickname != null && !groupNickname.isBlank())
                ? groupNickname
                : "用户" + member.getUserId();
        return new GroupMemberItemVo()
                .setUserId(member.getUserId())
                .setName(displayName)
                .setAvatar("")
                .setMute(mute)
                .setGroupNickname(groupNickname)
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

    private void ensureCreateGroupCapacity(int totalMembers) {
        int maxMembers = maxGroupMembers();
        if (totalMembers > maxMembers) {
            throw new GroupException(ResultCode.GROUP_OPERATION_FAILED, "群成员人数不能超过 " + maxMembers);
        }
    }

    private void ensureGroupCapacity(Long groupId, int addingCount) {
        long current = Optional.ofNullable(groupDomainRepository.countGroupMembers(groupId)).orElse(0L);
        ensureGroupCapacity(groupId, current, addingCount);
    }

    private void ensureGroupCapacity(Long groupId, long currentMembers, int addingCount) {
        int maxMembers = maxGroupMembers();
        long expected = currentMembers + Math.max(0, addingCount);
        if (expected > maxMembers) {
            throw new GroupException(ResultCode.GROUP_OPERATION_FAILED,
                    "群成员人数不能超过 " + maxMembers + "，当前群 " + currentMembers + " 人");
        }
    }

    private int maxGroupMembers() {
        return Math.max(1, systemRuntimeConfigReader.getInt(CONFIG_GROUP_MAX_MEMBERS, DEFAULT_GROUP_MAX_MEMBERS));
    }

    /**
     * 处理基于申请单的群邀请审批。
     */
    private String handleInviteRequestApproval(GroupInviteDto dto) {
        ImGroupInviteRequestPo request = Optional.ofNullable(groupDomainRepository.findInviteRequest(dto.getRequestId()))
                .orElseThrow(() -> new GroupException(ResultCode.GROUP_APPLY_NOT_FOUND, "群申请不存在"));
        if (request.getInviteStatus() != null && !IMApproveStatus.PENDING.getCode().equals(request.getInviteStatus().intValue())) {
            return "群申请已处理";
        }
        validateInviteRequestNotExpired(request);
        requireActiveGroup(request.getGroupId());
        validateInviteApprovalPermission(request, dto);

        if (IMApproveStatus.REJECTED.getCode().equals(dto.getApproveStatus())) {
            ImGroupInviteRequestPo rejectUpdate = new ImGroupInviteRequestPo()
                    .setId(request.getId())
                    .setInviteStatus(dto.getApproveStatus().shortValue())
                    .setOperatorId(dto.getUserId())
                    .setHandleTime(LocalDateTime.now(ZoneOffset.UTC));
            if (!Boolean.TRUE.equals(groupDomainRepository.modifyInviteRequest(rejectUpdate))) {
                throw new GroupException(ResultCode.GROUP_OPERATION_FAILED, "更新群申请状态失败");
            }
            notifyGroupInviteHandled(request, dto.getUserId(), dto.getApproveStatus());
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
            throw new GroupException(ResultCode.GROUP_OPERATION_FAILED, "更新群申请状态失败");
        }
        notifyGroupInviteHandled(request, dto.getUserId(), dto.getApproveStatus());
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
     * 构建群提示消息。普通群消息表的发送人有用户外键，不能使用系统用户 0。
     */
    private IMGroupMessage buildTipMessage(Long groupId, Long fromUserId, String message) {
        return IMGroupMessage.builder()
                .groupId(String.valueOf(groupId))
                .fromId(String.valueOf(fromUserId))
                .messageTempId(systemRequestId())
                .messageContentType(IMessageContentType.TIP.getCode())
                .messageType(IMessageType.GROUP_MESSAGE.getCode())
                .messageTime(DateTimeUtils.getCurrentUTCTimestamp())
                .readStatus(IMessageReadStatus.UNREAD.getCode())
                .messageBody(new IMessage.TextMessageBody().setText(message))
                .build();
    }

    /**
     * 服务端内部发消息的客户端请求 ID：im-message 强制非空（幂等键 fromId+messageTempId）。
     * 随机生成——tip/邀请这类事件可合法重复发生，确定性 ID 会被永久唯一约束吞掉后续消息。
     */
    private static String systemRequestId() {
        return "sys-" + UUID.randomUUID();
    }

    /**
     * 批量发送邀请消息
     */
    private void sendBatchInviteMessages(Long inviterId, List<ImGroupInviteRequestPo> requests, ImGroupPo group) {
        // 邀请人 + 全部被邀请人一次批量取资料，替代 N+1 次 findUser
        List<Long> userIds = new ArrayList<>();
        userIds.add(inviterId);
        requests.stream().map(ImGroupInviteRequestPo::getApplyUserId).filter(Objects::nonNull).forEach(userIds::add);
        Map<Long, ImUserDataPo> userMap = getUserMap(userIds);
        String inviterName = displayName(userMap.get(inviterId), inviterId);
        for (ImGroupInviteRequestPo request : requests) {
            Long inviteeId = request.getApplyUserId();
            if (inviteeId == null || Objects.equals(inviterId, inviteeId)) {
                continue;
            }
            ImUserDataPo inviteeInfo = userMap.get(inviteeId);
            // 被邀请人尚未入群，无法走群扇出：以 401 INVITE_TO_GROUP 单聊消息投递，
            // 消息体即客户端邀请气泡所需的完整 GroupInviteMessageBody，端到端驱动同意/拒绝审批。
            IMessage.GroupInviteMessageBody body = new IMessage.GroupInviteMessageBody()
                    .setRequestId(String.valueOf(request.getApplyId()))
                    .setGroupId(String.valueOf(request.getGroupId()))
                    .setGroupName(group != null ? group.getGroupName() : "")
                    .setGroupAvatar(group != null ? group.getGroupAvatar() : "")
                    .setInviterId(String.valueOf(inviterId))
                    .setInviterName(inviterName)
                    .setUserId(String.valueOf(inviteeId))
                    .setUserName(displayName(inviteeInfo, inviteeId))
                    .setApproveStatus(IMApproveStatus.PENDING.getCode());
            IMSingleMessage message = IMSingleMessage.builder()
                    .toId(String.valueOf(inviteeId))
                    .fromId(String.valueOf(inviterId))
                    .messageTempId(systemRequestId())
                    .messageContentType(IMessageContentType.INVITE_TO_GROUP.getCode())
                    .messageType(IMessageType.SINGLE_MESSAGE.getCode())
                    .messageTime(DateTimeUtils.getCurrentUTCTimestamp())
                    .readStatus(IMessageReadStatus.UNREAD.getCode())
                    .messageBody(body)
                    .build();
            groupDomainRepository.sendSingleMessage(message);
        }
    }

    /**
     * 发送入群通知
     */
    private void sendJoinNotification(Long groupId, Long inviterId, Long userId) {
        Map<Long, ImUserDataPo> userMap = getUserMap(Stream.of(inviterId, userId).filter(Objects::nonNull).distinct().toList());
        sendJoinNotification(groupId, inviterId,
                displayName(userMap.get(inviterId), inviterId), displayName(userMap.get(userId), userId));
    }

    /** 已解析好展示名的版本：批量加人时由调用方一次取齐资料，避免逐人回源。 */
    private void sendJoinNotification(Long groupId, Long inviterId, String inviterName, String inviteeName) {
        String message = "\"" + inviterName + "\" 邀请 \"" + inviteeName + "\" 加入群聊";
        groupDomainRepository.sendGroupMessage(buildTipMessage(groupId, inviterId, message));
    }

    /** 昵称兜底为 userId 字符串（资料缺失/未查到时）。 */
    private static String displayName(ImUserDataPo user, Long userId) {
        return user != null && StringUtils.hasText(user.getNickname()) ? user.getNickname() : String.valueOf(userId);
    }

    /**
     * 发送入群审批请求给管理员
     */
    private void sendJoinApprovalRequest(Long groupId, Long inviterId, Long inviteeId, ImGroupPo group) {
        // 按 (群,申请人) 加锁：判重与建行同一临界区，并发重复点击不会写出两条 pending
        String lockKey = LOCK_PREFIX + "join-apply:" + groupId + ":" + inviteeId;
        lockExecutor.execute(lockKey, () -> doSendJoinApprovalRequest(groupId, inviterId, inviteeId, group));
    }

    private void doSendJoinApprovalRequest(Long groupId, Long inviterId, Long inviteeId, ImGroupPo group) {
        // 幂等：同一 (群,申请人) 已有待处理申请则复用，不重复建行、不重复打扰管理员
        boolean alreadyPending = groupDomainRepository
                .listInviteRequests(groupId, IMApproveStatus.PENDING.getCode().shortValue())
                .stream()
                .anyMatch(r -> Objects.equals(r.getApplyUserId(), inviteeId));
        if (alreadyPending) {
            log.info("入群申请命中幂等: event=business.group action=join-apply status=idempotent groupId={} userId={}",
                    groupId, inviteeId);
            return;
        }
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
                group != null ? group.getOwnerId() : inviterId, JOIN_APPLY_REASON, LocalDateTime.now(ZoneOffset.UTC).plusDays(7));
        if (!Boolean.TRUE.equals(groupDomainRepository.createInviteRequest(request))) {
            throw new GroupException(ResultCode.GROUP_OPERATION_FAILED, "入群审批请求创建失败");
        }
        for (Long adminId : adminIds) {
            if (Objects.equals(adminId, inviteeId)) {
                continue;
            }
            Map<String, Object> attributes = new HashMap<>();
            attributes.put("groupId", groupId);
            attributes.put("groupName", group != null ? group.getGroupName() : "");
            attributes.put("groupAvatar", group != null ? group.getGroupAvatar() : "");
            attributes.put("inviterId", inviterId);
            attributes.put("inviterName", inviterInfo != null ? inviterInfo.getNickname() : String.valueOf(inviterId));
            attributes.put("approveStatus", IMApproveStatus.PENDING.getCode());
            notificationCenter.notify(String.valueOf(adminId),
                    NotificationEvent.of(NotificationEventType.GROUP_JOIN_REQUEST_CREATED)
                            .requestId(request.getApplyId())
                            .entity("group_invite", request.getApplyId())
                            .actor(inviteeId)
                            .target(adminId)
                            .attributes(attributes)
                            .build());
        }
    }

    private void notifyGroupInviteHandled(ImGroupInviteRequestPo request, Long operatorId, Integer approveStatus) {
        if (request == null || request.getApplyUserId() == null) {
            return;
        }
        Map<String, Object> attributes = new HashMap<>();
        attributes.put("groupId", request.getGroupId());
        attributes.put("approveStatus", approveStatus);
        attributes.put("accepted", IMApproveStatus.APPROVED.getCode().equals(approveStatus));
        notificationCenter.notify(String.valueOf(request.getApplyUserId()),
                NotificationEvent.of(NotificationEventType.GROUP_INVITE_HANDLED)
                        .requestId(request.getApplyId())
                        .entity("group_invite", request.getApplyId())
                        .actor(operatorId)
                        .target(request.getApplyUserId())
                        .attributes(attributes)
                        .build());
    }

    private void notifyGroupMemberRemoved(Long groupId, Long operatorId, Long targetUserId) {
        notificationCenter.notifyGroupMemberRemoved(groupId, operatorId, targetUserId);
    }

    private void notifyGroupMembers(Long groupId,
                                    NotificationEventType eventType,
                                    Long actorId,
                                    Long targetUserId,
                                    Map<String, Object> extraAttributes) {
        notificationCenter.notifyGroupMembers(groupId, eventType, actorId, targetUserId, extraAttributes);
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
                throw new GroupException(ResultCode.GROUP_MEMBER_NOT_IN, "操作者不在群聊中");
            }

            // 只有群主和管理员可以踢人
            if (!isAdminRole(operator)) {
                throw new GroupException(ResultCode.GROUP_PERMISSION_DENIED, "无权限执行此操作");
            }

            // 查找目标成员
            ImGroupMemberPo target = groupDomainRepository.findGroupMember(dto.getGroupId(), dto.getTargetUserId());
            if (target == null) {
                throw new GroupException(ResultCode.GROUP_MEMBER_NOT_IN, "目标用户不在群聊中");
            }

            // 管理员不能踢群主和其他管理员
            if (isAdmin(operator) && (isOwner(target) || isAdmin(target))) {
                    throw new GroupException(ResultCode.GROUP_CANNOT_REMOVE_ADMIN, "管理员无法移除群主或其他管理员");
            }

            // 群主不能踢自己
            if (dto.getUserId().equals(dto.getTargetUserId())) {
                throw new GroupException(ResultCode.GROUP_REMOVE_SELF, "不能移除自己");
            }

            // 执行踢人
            if (!Boolean.TRUE.equals(groupDomainRepository.removeGroupMemberByPk(target.getId()))) {
                throw new GroupException(ResultCode.GROUP_OPERATION_FAILED, "移除成员失败");
            }
            refreshGroupMemberCount(dto.getGroupId());
            generateGroupAvatar(dto.getGroupId());

            // 清除该成员在群组中的禁言状态与成员策略快照
            muteService.unmuteUserInGroup(String.valueOf(dto.getGroupId()), String.valueOf(dto.getTargetUserId()));
            groupMemberPolicyEvictor.evictMember(dto.getGroupId(), dto.getTargetUserId());

            // 发送群操作消息
            sendGroupOperationWithTarget(dto.getGroupId(), IMessageContentType.KICK_FROM_GROUP,
                    dto.getUserId(), dto.getTargetUserId(), "移出群聊");
            // 剩余成员由可靠 1005 KICK_FROM_GROUP 就地更新；被移出者本人无法收群扇出，单独定向通知（单轨）
            notifyGroupMemberRemoved(dto.getGroupId(), dto.getUserId(), dto.getTargetUserId());

            log.info("群成员移除成功: event=business.group action=remove-member status=success groupId={} operatorId={} targetUserId={}",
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
                throw new GroupException(ResultCode.GROUP_ADMIN_ONLY_OWNER, "只有群主可以设置管理员");
            }

            // 查找目标成员
            ImGroupMemberPo target = groupDomainRepository.findGroupMember(dto.getGroupId(), dto.getTargetUserId());
            if (target == null) {
                throw new GroupException(ResultCode.GROUP_MEMBER_NOT_IN, "目标用户不在群聊中");
            }

            // 不能设置群主为管理员
            if (isOwner(target)) {
                throw new GroupException(ResultCode.GROUP_OWNER_ROLE_IMMUTABLE, "不能更改群主的角色");
            }

            // 更新角色
            Integer oldRole = toBusinessRole(target.getGroupRole());
            Integer newRole = IMemberStatus.ADMIN.getCode().equals(dto.getRole())
                    ? IMemberStatus.ADMIN.getCode()
                    : IMemberStatus.NORMAL.getCode();

            target.setGroupRole(toSchemaGroupRole(newRole));
            if (!groupDomainRepository.modifyGroupMember(target)) {
                throw new GroupException(ResultCode.GROUP_OPERATION_FAILED, "设置管理员失败");
            }

            // 发送群操作消息
            boolean isPromote = IMemberStatus.ADMIN.getCode().equals(newRole);
            IMessageContentType actionType = isPromote ? IMessageContentType.PROMOTE_TO_ADMIN : IMessageContentType.DEMOTE_FROM_ADMIN;
            String action = isPromote ? "设为管理员" : "取消管理员";
            Map<String, Object> extra = Map.of("newRole", newRole, "oldRole", oldRole);
            sendGroupOperationWithTarget(dto.getGroupId(), actionType,
                    dto.getUserId(), dto.getTargetUserId(), action, extra);
            // 成员由可靠 1005 PROMOTE/DEMOTE 就地更新角色，无需再发 903 广播（单轨）

            log.info("群管理员角色更新成功: event=business.group action=set-admin status=success groupId={} targetUserId={} role={}",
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
                throw new GroupException(ResultCode.GROUP_TRANSFER_ONLY_OWNER, "只有群主可以移交群主");
            }

            // 查找新群主
            ImGroupMemberPo newOwner = groupDomainRepository.findGroupMember(dto.getGroupId(), dto.getTargetUserId());
            if (newOwner == null) {
                throw new GroupException(ResultCode.GROUP_MEMBER_NOT_IN, "目标用户不在群聊中");
            }

            // 不能移交给自己
            if (dto.getUserId().equals(dto.getTargetUserId())) {
                throw new GroupException(ResultCode.GROUP_OWNER_TRANSFER_SELF, "不能移交给自己");
            }

            // 保存原群主的「成为群主时间」快照，供回滚时精确恢复（不可用 now() 篡改）
            LocalDateTime originalBecameOwnerTime = currentOwner.getBecameOwnerTime();

            // 更新原群主为普通成员
            ImGroupMemberPo oldOwnerUpdate = new ImGroupMemberPo()
                    .setId(currentOwner.getId())
                    .setGroupRole(GROUP_ROLE_MEMBER)
                    .setBecameOwnerTime(null);
            if (!groupDomainRepository.modifyGroupMember(oldOwnerUpdate)) {
                throw new GroupException(ResultCode.GROUP_OPERATION_FAILED, "更新原群主角色失败");
            }

            // 更新新群主
            ImGroupMemberPo newOwnerUpdate = new ImGroupMemberPo()
                    .setId(newOwner.getId())
                    .setGroupRole(GROUP_ROLE_OWNER)
                    .setBecameOwnerTime(LocalDateTime.now(ZoneOffset.UTC));
            if (!groupDomainRepository.modifyGroupMember(newOwnerUpdate)) {
                // 仅步骤1已提交，回滚原群主角色（becameOwnerTime 恢复为原值而非 now）
                groupDomainRepository.modifyGroupMember(new ImGroupMemberPo()
                        .setId(currentOwner.getId())
                        .setGroupRole(GROUP_ROLE_OWNER)
                        .setBecameOwnerTime(originalBecameOwnerTime));
                throw new GroupException(ResultCode.GROUP_OPERATION_FAILED, "设置新群主失败");
            }

            // 更新群信息：owner_id 必须与成员表角色保持一致。此步失败须回滚已提交的两次成员角色变更，
            // 否则成员表(新群主/旧成员) 与 im_group_base.owner_id(仍指向旧群主) 会永久矛盾且无自愈入口。
            // 跨 Dubbo 无分布式事务，只能靠补偿；同群移交已由分布式锁串行化，补偿不会与其他移交交错。
            ImGroupPo group = groupDomainRepository.queryGroup(dto.getGroupId());
            if (group == null || !groupDomainRepository.modifyGroup(group.setOwnerId(dto.getTargetUserId()))) {
                rollbackOwnerTransfer(currentOwner, newOwner, originalBecameOwnerTime);
                throw new GroupException(ResultCode.GROUP_OPERATION_FAILED, "更新群主信息失败");
            }

            // 发送群操作消息
            Map<String, Object> extra = Map.of(
                    "oldOwner", dto.getUserId(),
                    "newOwner", dto.getTargetUserId()
            );
            sendGroupOperationWithTarget(dto.getGroupId(), IMessageContentType.TRANSFER_GROUP_OWNER,
                    dto.getUserId(), dto.getTargetUserId(), "设为新群主", extra);
            // 成员由可靠 1005 TRANSFER_GROUP_OWNER 就地更新新老群主角色，无需再发 903 广播（单轨）

            log.info("群主移交成功: event=business.group action=transfer-owner status=success groupId={} oldOwnerId={} newOwnerId={}",
                    dto.getGroupId(), dto.getUserId(), dto.getTargetUserId());
        });
    }

    /**
     * 移交群主失败补偿：把新/老群主的角色回滚到移交前，消除「成员表角色 ↔ group.owner_id」不一致。
     * 每步独立 try-catch、尽力而为——补偿再失败只告警（需人工介入），不掩盖触发回滚的原始异常。
     */
    private void rollbackOwnerTransfer(ImGroupMemberPo currentOwner, ImGroupMemberPo newOwner,
                                       LocalDateTime originalBecameOwnerTime) {
        try {
            // 新群主降回普通成员（becameOwnerTime 对非群主无意义，copyNonNullProperties 亦无法置 null，故不动）
            groupDomainRepository.modifyGroupMember(new ImGroupMemberPo()
                    .setId(newOwner.getId())
                    .setGroupRole(GROUP_ROLE_MEMBER));
        } catch (Exception e) {
            log.error("群主移交回滚失败: event=business.group action=rollback-transfer-owner status=failed rollbackTarget=newOwner groupMemberId={}",
                    newOwner.getId(), e);
        }
        try {
            groupDomainRepository.modifyGroupMember(new ImGroupMemberPo()
                    .setId(currentOwner.getId())
                    .setGroupRole(GROUP_ROLE_OWNER)
                    .setBecameOwnerTime(originalBecameOwnerTime));
        } catch (Exception e) {
            log.error("群主移交回滚失败: event=business.group action=rollback-transfer-owner status=failed rollbackTarget=currentOwner groupMemberId={}",
                    currentOwner.getId(), e);
        }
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
                throw new GroupException(ResultCode.GROUP_JOIN_WAY_INVALID, "无效的加入方式");
            }

            ImGroupExtPo update = loadGroupExt(dto.getGroupId())
                    .setJoinType(GroupViewAssembler.toSchemaJoinType(dto.getApplyJoinType()));
            if (!Boolean.TRUE.equals(groupDomainRepository.createOrModifyGroupExt(update))) {
                throw new GroupException(ResultCode.GROUP_OPERATION_FAILED, "设置加入方式失败");
            }

            // 发送群操作消息
            String description = "群加入方式已设置为：" + joinStatus.getDesc();
            Map<String, Object> extra = Map.of("joinMode", dto.getApplyJoinType());
            sendGroupOperationWithoutTarget(dto.getGroupId(), IMessageContentType.SET_GROUP_JOIN_MODE,
                    dto.getUserId(), description, extra);
            // 成员由可靠 1005 SET_GROUP_JOIN_MODE 就地更新加入方式，无需再发 903 广播（单轨）

            log.info("群加入方式设置成功: event=business.group action=set-join-mode status=success groupId={} joinType={}",
                    dto.getGroupId(), dto.getApplyJoinType());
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
                throw new GroupException(ResultCode.GROUP_MEMBER_NOT_IN, "操作者不在群聊中");
            }

            if (!isAdminRole(operator)) {
                throw new GroupException(ResultCode.GROUP_PERMISSION_DENIED, "无权限执行此操作");
            }

            // 查找目标成员
            ImGroupMemberPo target = groupDomainRepository.findGroupMember(dto.getGroupId(), dto.getTargetUserId());
            if (target == null) {
                throw new GroupException(ResultCode.GROUP_MEMBER_NOT_IN, "目标用户不在群聊中");
            }

            // 管理员不能禁言群主和其他管理员
            if (isAdmin(operator) && (isOwner(target) || isAdmin(target))) {
                    throw new GroupException(ResultCode.GROUP_CANNOT_MUTE_ADMIN, "无法禁言群主或其他管理员");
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
                throw new GroupException(ResultCode.GROUP_OPERATION_FAILED, "更新禁言状态失败");
            }

            // 发送群操作消息
            IMessageContentType actionType = isMute ? IMessageContentType.MUTE_MEMBER : IMessageContentType.UNMUTE_MEMBER;
            String action = isMute ? "禁言" : "解除禁言";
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
            // 成员由可靠 1005 MUTE/UNMUTE 就地更新禁言状态，无需再发 903 广播（单轨）

            log.info("群成员禁言设置成功: event=business.group action=mute-member status=success groupId={} targetUserId={} mute={} muteEndTime={}",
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
                throw new GroupException(ResultCode.GROUP_OPERATION_FAILED, "设置全员禁言失败");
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
            // 成员由可靠 1005 MUTE_ALL/UNMUTE_ALL 就地更新全员禁言状态，无需再发 903 广播（单轨）

            log.info("群全员禁言设置成功: event=business.group action=mute-all status=success groupId={} muteAll={}",
                    dto.getGroupId(), dto.getMuteAll());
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
                throw new GroupException(ResultCode.GROUP_DISBAND_ONLY_OWNER, "只有群主可以解散群组");
            }

            // 发送解散通知（在删除成员前发送，确保所有成员能收到）
            sendGroupOperationWithoutTarget(dto.getGroupId(), IMessageContentType.REMOVE_GROUP,
                    dto.getUserId(), "群组已被群主解散", null);
            notifyGroupMembers(dto.getGroupId(), NotificationEventType.GROUP_DISMISSED, dto.getUserId(), null,
                    Map.of("operationType", IMessageContentType.REMOVE_GROUP.getCode()));

            // 获取所有成员并删除
            List<ImGroupMemberPo> members = groupDomainRepository.listGroupMembers(dto.getGroupId());
            for (ImGroupMemberPo member : members) {
                muteService.unmuteUserInGroup(String.valueOf(dto.getGroupId()), String.valueOf(member.getUserId()));
            }
            groupDomainRepository.removeGroupMembersByGroup(dto.getGroupId());
            muteService.unmuteAllInGroup(String.valueOf(dto.getGroupId()));
            groupMemberPolicyEvictor.evictGroup(dto.getGroupId(),
                    members.stream().map(ImGroupMemberPo::getUserId).toList());
            rejectPendingInviteRequestsOnDismiss(dto.getGroupId(), dto.getUserId());
            Optional.ofNullable(groupDomainRepository.listGroupNotices(dto.getGroupId()))
                    .orElseGet(Collections::emptyList)
                    .forEach(notice -> groupDomainRepository.removeGroupNotice(notice.getId()));
            groupDomainRepository.removeGroupExt(dto.getGroupId());

            if (!Boolean.TRUE.equals(groupDomainRepository.removeGroup(dto.getGroupId()))) {
                throw new GroupException(ResultCode.GROUP_OPERATION_FAILED, "解散群组失败");
            }

            log.info("群组解散成功: event=business.group action=dismiss status=success groupId={} operatorId={} memberCount={}",
                    dto.getGroupId(), dto.getUserId(), members.size());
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
                throw new GroupException(ResultCode.GROUP_OPERATION_FAILED, "设置群公告失败");
            }

            // 发送群操作消息
            String description = "群公告已更新：" + dto.getNotification();
            Map<String, Object> extra = Map.of("announcement", dto.getNotification());
            sendGroupOperationWithoutTarget(dto.getGroupId(), IMessageContentType.SET_GROUP_ANNOUNCEMENT,
                    dto.getUserId(), description, extra);
            // 成员由可靠 1005 SET_GROUP_ANNOUNCEMENT 就地更新群公告并刷新会话，无需再发 903 广播（单轨）

            log.info("群公告设置成功: event=business.group action=set-announcement status=success groupId={} operatorId={} textLength={}",
                    dto.getGroupId(), dto.getUserId(),
                    dto.getNotification() == null ? 0 : dto.getNotification().length());
        });
    }

    // ==================== 群管理辅助方法 ====================

    /**
     * 验证管理员权限
     */
    private void validateAdminPermission(Long groupId, Long userId) {
        ImGroupMemberPo operator = groupDomainRepository.findGroupMember(groupId, userId);
        if (operator == null) {
            throw new GroupException(ResultCode.GROUP_MEMBER_NOT_IN, "操作者不在群聊中");
        }

        if (!isAdminRole(operator)) {
            throw new GroupException(ResultCode.GROUP_PERMISSION_DENIED, "无权限执行此操作");
        }
    }

    /**
     * 校验用户为群成员（查询群资料、成员列表等只读操作）。
     *
     * @return 校验通过的成员行——调用方若还需要该行（如取本人的群备注），直接复用即可，不必再查一次
     */
    private ImGroupMemberPo validateGroupMembership(Long groupId, Long userId) {
        if (groupId == null || userId == null) {
            throw new GroupException(ResultCode.PARAM_ERROR, "群组或用户参数无效");
        }
        ImGroupMemberPo member = groupDomainRepository.findGroupMember(groupId, userId);
        if (member == null || !isNormalMember(member)) {
            throw new GroupException(ResultCode.GROUP_MEMBER_NOT_IN, "用户不在群聊中");
        }
        return member;
    }

    /**
     * 校验群申请审批权限：被邀请人可处理自己的<b>邀请</b>；群主/管理员可处理<b>入群申请</b>。
     * 入群申请的申请人本人不得自批（否则「需审批」形同虚设）。
     */
    private void validateInviteApprovalPermission(ImGroupInviteRequestPo request, GroupInviteDto dto) {
        if (Objects.equals(request.getApplyUserId(), dto.getUserId()) && !isJoinApplication(request)) {
            return;
        }
        validateAdminPermission(request.getGroupId(), dto.getUserId());
    }

    /**
     * 该申请单是否「入群申请」（而非「他人邀请」）。表无 inviter/type 列，以固定申请理由做最小区分：
     * 邀请人若恰好把邀请语写成同一文本会退化为需管理员审批（失败关闭，不会放宽权限）。
     */
    private static boolean isJoinApplication(ImGroupInviteRequestPo request) {
        return JOIN_APPLY_REASON.equals(request.getApplyReason());
    }

    /** 群必须存在且未解散（软删后查不到；group_status=-1 亦视为已删除）。 */
    private ImGroupPo requireActiveGroup(Long groupId) {
        ImGroupPo group = groupDomainRepository.queryGroup(groupId);
        if (group == null || (group.getGroupStatus() != null && group.getGroupStatus() == GROUP_STATUS_DELETED)) {
            throw new GroupException(ResultCode.GROUP_NOT_FOUND, "群不存在或已解散");
        }
        return group;
    }

    /** 群解散：一次性拒绝该群全部待处理申请，并逐个通知申请人（申请单不能永远悬着）。 */
    private void rejectPendingInviteRequestsOnDismiss(Long groupId, Long operatorId) {
        try {
            List<ImGroupInviteRequestPo> pending = Optional.ofNullable(
                            groupDomainRepository.listInviteRequests(groupId, IMApproveStatus.PENDING.getCode().shortValue()))
                    .orElseGet(Collections::emptyList);
            if (pending.isEmpty()) {
                return;
            }
            int affected = groupDomainRepository.modifyPendingInviteRequestsByGroup(
                    groupId, IMApproveStatus.REJECTED.getCode().shortValue(), operatorId);
            pending.forEach(req -> notifyGroupInviteHandled(req, operatorId, IMApproveStatus.REJECTED.getCode()));
            log.info("群解散批量拒绝待处理申请: event=business.group action=dismiss-reject-pending status=success groupId={} pending={} affected={}",
                    groupId, pending.size(), affected);
        } catch (Exception e) {
            // 申请单清理是解散的附属动作：失败只告警，不阻断解散（悬置申请后续审批会被 requireActiveGroup 拦下）
            log.warn("群解散批量拒绝待处理申请失败: event=business.group action=dismiss-reject-pending status=degraded groupId={} reason={}",
                    groupId, e.getMessage());
        }
    }

    /**
     * 校验群申请未过期。
     */
    private void validateInviteRequestNotExpired(ImGroupInviteRequestPo request) {
        if (request.getExpireTime() != null
                && LocalDateTime.now(ZoneOffset.UTC).isAfter(request.getExpireTime())) {
            throw new GroupException(ResultCode.GROUP_INVITE_EXPIRED, "群邀请或申请已过期");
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
                .fromId(String.valueOf(operatorId))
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
        // 自操作（如退群，operator==target）省略「将 "Y"」，避免「"张三" 将 "张三" 退出群聊」；action 用主动式。
        String description = java.util.Objects.equals(operatorId, targetId)
                ? "\"" + operatorName + "\" " + action
                : "\"" + operatorName + "\" 将 \"" + targetName + "\" " + action;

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
     * 创建或更新当前置顶公告，并同步群公告版本。
     */
    private boolean upsertTopNotice(Long groupId, Long publisherId, String noticeContent) {
        if (!StringUtils.hasText(noticeContent)) {
            return false;
        }
        ImGroupPo group = Optional.ofNullable(groupDomainRepository.queryGroup(groupId))
                .orElseThrow(() -> new GroupException(ResultCode.GROUP_NOT_FOUND, "群组不存在"));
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
            throw new GroupException(ResultCode.GROUP_OPERATION_FAILED, "更新群成员数量失败");
        }
    }

}
