package com.xy.lucky.business.service.impl;

import com.xy.lucky.business.api.dto.relationship.*;
import com.xy.lucky.business.api.vo.common.BooleanResultVo;
import com.xy.lucky.business.api.vo.relationship.*;
import com.xy.lucky.business.common.LockExecutor;
import com.xy.lucky.business.config.BusinessRpcClients;
import com.xy.lucky.business.domain.mapper.RelationshipMapper;
import com.xy.lucky.business.domain.mapper.UserMapper;
import com.xy.lucky.business.exception.MessageException;
import com.xy.lucky.business.notification.NotificationCenter;
import com.xy.lucky.business.notification.NotificationEvent;
import com.xy.lucky.business.notification.NotificationEventType;
import com.xy.lucky.business.repository.friendship.FriendshipRelationRepository;
import com.xy.lucky.business.risk.BusinessRiskGuard;
import com.xy.lucky.business.service.GroupViewAssembler;
import com.xy.lucky.business.service.RelationshipService;
import com.xy.lucky.core.enums.IMBlackSource;
import com.xy.lucky.domain.po.*;
import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.rpc.api.risk.enums.RiskScene;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.rpc.RpcException;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class RelationshipServiceImpl implements RelationshipService {

    private static final String LOCK_PREFIX = "lock:relationship:";

    private final LockExecutor lockExecutor;
    private final UserMapper userMapper;
    private final RelationshipMapper relationshipMapper;
    private final GroupViewAssembler groupViewAssembler;
    private final FriendshipRelationRepository friendshipRelationRepository;
    private final NotificationCenter notificationCenter;
    private final BusinessRpcClients businessRpcClients;
    private final BusinessRiskGuard businessRiskGuard;

    @Override
    public ContactsListVo contacts(Long userId, Long sequence) {
        List<ImFriendshipPo> relations = friendshipRelationRepository.listFriendships(userId, sequence);
        if (CollectionUtils.isEmpty(relations)) {
            return relationshipMapper.toContactsListVo(Collections.emptyList());
        }
        List<Long> friendIds = relations.stream()
                .map(ImFriendshipPo::getFriendId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (CollectionUtils.isEmpty(friendIds)) {
            return relationshipMapper.toContactsListVo(Collections.emptyList());
        }
        Map<Long, ImUserDataPo> userMap = Optional.ofNullable(friendshipRelationRepository.listUserDataByIds(friendIds))
                .orElseGet(Collections::emptyList)
                .stream()
                .filter(Objects::nonNull)
                .collect(Collectors.toMap(ImUserDataPo::getUserId, Function.identity(), (a, b) -> a));
        // 已拉黑的不出现在联系人列表（一次批量查，不做 N 次判定）
        Set<Long> blockedIds = new HashSet<>(friendshipRelationRepository.listBlockedIds(userId, friendIds));

        List<FriendProfileVo> list = relations.stream()
                .filter(rel -> !blockedIds.contains(rel.getFriendId()))
                .map(rel -> {
                    ImUserDataPo user = userMap.get(rel.getFriendId());
                    if (user == null) {
                        return null;
                    }
                    // 备注就在关系行上，无需再批量回源
                    return relationshipMapper.toFriendProfile(rel, userId, rel.getRemark(), user);
                })
                .filter(Objects::nonNull)
                .toList();
        return relationshipMapper.toContactsListVo(list);
    }

    @Override
    public GroupsListVo groups(Long userId) {
        List<ImGroupPo> groups = friendshipRelationRepository.listGroupsByUser(userId);
        if (CollectionUtils.isEmpty(groups)) {
            return relationshipMapper.toGroupsListVo(Collections.emptyList());
        }
        // 传 userId：群备注私有，只回填本人那一份
        List<GroupSummaryVo> summaries = groupViewAssembler.toGroupSummaryVos(groups, userId);
        return relationshipMapper.toGroupsListVo(summaries);
    }

    @Override
    public NewFriendsListVo newFriends(Long userId) {
        List<ImFriendshipRequestPo> requests = friendshipRelationRepository.listFriendshipRequests(userId, null);
        if (CollectionUtils.isEmpty(requests)) {
            return relationshipMapper.toNewFriendsListVo(Collections.emptyList());
        }
        List<Long> fromIds = requests.stream()
                .map(ImFriendshipRequestPo::getUserId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<Long, ImUserDataPo> userMap = Optional.ofNullable(friendshipRelationRepository.listUserDataByIds(fromIds))
                .orElseGet(Collections::emptyList)
                .stream()
                .filter(Objects::nonNull)
                .collect(Collectors.toMap(ImUserDataPo::getUserId, Function.identity(), (a, b) -> a));

        List<FriendshipRequestVo> list = requests.stream()
                .map(req -> relationshipMapper.toFriendshipRequest(req, userMap.get(req.getUserId())))
                .toList();
        return relationshipMapper.toNewFriendsListVo(list);
    }

    @Override
    public FriendProfileVo getFriendInfo(FriendDetailQueryDto request) {
        Long ownerId = request.getFromId();
        Long toId = request.getToId();
        ImUserDataPo userData = friendshipRelationRepository.findUserData(toId);
        if (userData == null) {
            throw new MessageException(ResultCode.USER_NOT_FOUND, "用户不存在");
        }
        // 关系行本来就要查（判定 isFriend），备注顺带带出，不额外多一次回源
        ImFriendshipPo relation = friendshipRelationRepository.findFriendship(ownerId, toId);
        boolean isFriend = relation != null;
        Integer flag = isFriend ? 1 : 0;
        String remark = isFriend ? relation.getRemark() : null;
        return relationshipMapper.toFriendProfile(ownerId, toId, flag, remark, userData);
    }

    @Override
    public FriendSearchListVo getFriendInfoList(FriendSearchDto request) {
        String keyword = Optional.ofNullable(request.getKeyword()).orElse("").trim();
        if (keyword.isEmpty()) {
            return relationshipMapper.toFriendSearchListVo(Collections.emptyList());
        }
        List<FriendProfileVo> list = Optional.ofNullable(friendshipRelationRepository.searchUserDataByKeyword(keyword))
                .orElseGet(Collections::emptyList)
                .stream()
                .filter(Objects::nonNull)
                .map(userMapper::toFriendProfileVo)
                .toList();
        return relationshipMapper.toFriendSearchListVo(list);
    }

    @Override
    public String addFriend(FriendAddDto request) {
        if (Objects.equals(request.getFromId(), request.getToId())) {
            throw new MessageException(ResultCode.RELATION_ADD_SELF, "不能添加自己为好友");
        }
        businessRiskGuard.check(
                RiskScene.FRIEND_REQUEST,
                request.getFromId(),
                String.valueOf(request.getToId()),
                Map.of());
        String lockKey = LOCK_PREFIX + "add:" + request.getFromId() + ":" + request.getToId();
        return lockExecutor.execute(lockKey, () -> {
            if (friendshipRelationRepository.findUserData(request.getToId()) == null) {
                throw new MessageException(ResultCode.USER_NOT_FOUND, "用户不存在");
            }
            if (friendshipRelationRepository.findFriendship(request.getFromId(), request.getToId()) != null) {
                throw new MessageException(ResultCode.RELATION_ALREADY_FRIEND, "已是好友");
            }
            if (friendshipRelationRepository.findPendingFriendRequest(request.getFromId(), request.getToId()) != null) {
                throw new MessageException(ResultCode.RELATION_REQUEST_SENT, "好友请求已发送，请等待对方处理");
            }
            if (friendshipRelationRepository.findPendingFriendRequest(request.getToId(), request.getFromId()) != null) {
                throw new MessageException(ResultCode.RELATION_REQUEST_MUTUAL, "对方已向你发送好友请求，请在新的好友中处理");
            }
            Long applyId = businessRpcClients.getBizIdService().nextFriendApplyId();
            ImFriendshipRequestPo po = relationshipMapper.toNewFriendRequestPo(request)
                    .setId(businessRpcClients.getBizIdService().nextFriendshipRequestId())
                    .setApplyId(applyId)
                    .setUserId(request.getFromId())
                    .setTargetId(request.getToId())
                    .setExpireTime(LocalDateTime.now(ZoneOffset.UTC).plusDays(7));
            if (!friendshipRelationRepository.createFriendshipRequest(po)) {
                throw new MessageException(ResultCode.RELATION_OPERATION_FAILED, "添加好友请求失败");
            }
            notifyFriendRequestCreated(po);
            log.info("好友申请创建成功: event=business.relationship action=create-request status=success applyId={} fromId={} toId={}",
                    applyId, request.getFromId(), request.getToId());
            return String.valueOf(applyId);
        });
    }

    @Override
    public void approveFriend(FriendApproveDto request, Long approverId) {
        String lockKey = LOCK_PREFIX + "approve:" + request.getId();
        // 好友关系与请求状态均为跨 Dubbo 写、不构成本地事务（原 @Transactional 是名义事务，已移除以免误导）。
        // createBidirectionalFriendship 内部自行回滚半成品；状态更新失败可由幂等重试自愈（已建关系则跳过）。
        ApproveOutcome outcome = lockExecutor.execute(lockKey, () -> {
            ImFriendshipRequestPo friendshipRequest = Optional.ofNullable(
                            friendshipRelationRepository.findFriendshipRequestByApplyId(request.getId()))
                    .orElseThrow(() -> new MessageException(ResultCode.RELATION_FRIEND_NOT_FOUND, "好友请求不存在"));

            // 审批者必须是该请求的收件人(targetId)：否则任意用户按 id 即可审批他人收到的邀请（IDOR）。
            // 非收件人等同「请求不存在」——不泄露其存在。approverId 取自网关可信身份。
            if (!Objects.equals(approverId, friendshipRequest.getTargetId())) {
                throw new MessageException(ResultCode.RELATION_FRIEND_NOT_FOUND, "好友请求不存在");
            }

            if (friendshipRequest.getApplyStatus() != null && friendshipRequest.getApplyStatus() != 0) {
                throw new MessageException(ResultCode.RELATION_REQUEST_HANDLED, "好友请求已处理");
            }
            if (friendshipRequest.getExpireTime() != null
                    && friendshipRequest.getExpireTime().isBefore(LocalDateTime.now(ZoneOffset.UTC))) {
                throw new MessageException(ResultCode.RELATION_REQUEST_EXPIRED, "好友请求已过期");
            }

            Short status = request.getApproveStatus() == null ? null : request.getApproveStatus().shortValue();
            if (status == null) {
                throw new MessageException(ResultCode.RELATION_APPROVAL_INVALID, "审批状态无效");
            }

            if (status == 1) {
                // 两向各自判存补建（幂等）：上次审批若只成功写了一向，重试可补齐另一向而非跳过
                createBidirectionalFriendship(friendshipRequest.getUserId(), friendshipRequest.getTargetId());
            }
            if (!friendshipRelationRepository.modifyFriendshipRequestStatus(request.getId(), status)) {
                throw new MessageException(ResultCode.RELATION_OPERATION_FAILED, "好友请求状态更新失败");
            }
            return new ApproveOutcome(friendshipRequest, status);
        });
        // 通知移出锁与写路径：失败只告警、绝不回滚已建立的好友关系（与 blockFriend/updateFriendRemark 一致）
        try {
            notifyFriendRequestHandled(outcome.request(), outcome.status());
        } catch (Exception e) {
            log.warn("好友申请处理通知失败: event=business.relationship action=notify-request-handled status=degraded applyId={} reason={}",
                    request.getId(), e.getMessage());
        }
        log.info("好友申请审批完成: event=business.relationship action=approve-request status=success applyId={} approverId={} approveStatus={}",
                request.getId(), approverId, outcome.status());
    }

    /** approveFriend 临界区产出：好友请求与审批结果，供锁外发通知用。 */
    private record ApproveOutcome(ImFriendshipRequestPo request, Short status) {
    }

    @Override
    public void delFriend(FriendDeleteDto request) {
        String lockKey = LOCK_PREFIX + "delete:" + request.getFromId() + ":" + request.getToId();
        lockExecutor.execute(lockKey, () -> {
            // 备注就在关系行上，软删关系即连同备注一起失效；重新加好友会插入新行（备注不会「复活」）
            friendshipRelationRepository.removeFriendship(request.getFromId(), request.getToId());
            friendshipRelationRepository.removeFriendship(request.getToId(), request.getFromId());
            notifyFriendRemoved(request.getFromId(), request.getToId());
            notifyFriendRemoved(request.getToId(), request.getFromId());
            log.info("好友关系删除成功: event=business.relationship action=delete-friend status=success fromId={} toId={}",
                    request.getFromId(), request.getToId());
        });
    }

    /**
     * 修改好友备注。备注私有——只写 fromId→toId 这一行，对方看不到也收不到通知。
     *
     * <p>本接口专职设备注，故沿用「传空即清空」语义：remark 为 null/空白都表示清空备注。
     * （群成员那边的 /member/update 是多字段 PATCH，null 表示不改，两者语义不同是接口形态决定的。）
     */
    @Override
    public BooleanResultVo updateFriendRemark(FriendRemarkUpdateDto request) {
        String lockKey = LOCK_PREFIX + "remark:" + request.getFromId() + ":" + request.getToId();
        String remark = normalizeRemark(request.getRemark());
        Boolean ok = lockExecutor.execute(lockKey, () -> {
            if (friendshipRelationRepository.findFriendship(request.getFromId(), request.getToId()) == null) {
                throw new MessageException(ResultCode.RELATION_NOT_FRIEND, "对方不是您的好友");
            }
            if (!friendshipRelationRepository.updateFriendRemark(request.getFromId(), request.getToId(), remark)) {
                throw new MessageException(ResultCode.RELATION_OPERATION_FAILED, "修改好友备注失败");
            }
            return true;
        });
        // 备注落在关系行上，update_time 已随之 bump → 其余端下次增量拉取 contacts 即可带出；
        // 这里的广播只是让它们「立刻」去拉，与 blacklist 的处理一致。
        notifyFriendRemarkUpdated(request.getFromId(), request.getToId(), remark);
        return new BooleanResultVo(Boolean.TRUE.equals(ok));
    }

    /** 备注归一化：null/空白 → null（清空），其余去除首尾空白。null 与 "" 不再是两种状态。 */
    private static String normalizeRemark(String remark) {
        if (!StringUtils.hasText(remark)) {
            return null;
        }
        return remark.trim();
    }

    /**
     * 好友备注变更只广播给操作者本人的多端：好友备注是私有数据，
     * 被备注的一方既看不到也不应感知（与 FRIEND_BLACKLIST_CHANGED 同理）。
     */
    private void notifyFriendRemarkUpdated(Long ownerId, Long friendId, String remark) {
        try {
            notificationCenter.notify(String.valueOf(ownerId),
                    NotificationEvent.of(NotificationEventType.FRIEND_REMARK_UPDATED)
                            .requestId(ownerId + ":" + friendId + ":" + System.currentTimeMillis())
                            .entity("friendship", ownerId + ":" + friendId)
                            .actor(ownerId)
                            .target(friendId)
                            .attribute("friendId", friendId)
                            // 携带新值，其余端可就地更新而不必立刻回源；清空时下发空串以示「已无备注」
                            .attribute("remark", remark == null ? "" : remark)
                            .build());
        } catch (Exception e) {
            // 广播失败不影响备注本身，最终一致由下次增量拉取兜底
            log.warn("好友备注同步通知失败: event=business.relationship action=notify-remark-updated status=degraded ownerId={} friendId={} reason={}",
                    ownerId, friendId, e.getMessage());
        }
    }

    // ==================== 黑名单（单向：fromId 拉黑 toId，对方无感知） ====================

    @Override
    public BlacklistVo blacklist(Long userId) {
        List<ImFriendBlacklistPo> records = friendshipRelationRepository.listBlacklist(userId);
        if (CollectionUtils.isEmpty(records)) {
            return new BlacklistVo(Collections.emptyList());
        }
        List<Long> targetIds = records.stream()
                .map(ImFriendBlacklistPo::getTargetId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<Long, ImUserDataPo> userMap = Optional.ofNullable(friendshipRelationRepository.listUserDataByIds(targetIds))
                .orElseGet(Collections::emptyList)
                .stream()
                .filter(Objects::nonNull)
                .collect(Collectors.toMap(ImUserDataPo::getUserId, Function.identity(), (a, b) -> a));
        // 拉黑与好友关系解耦：被拉黑者未必是好友，故按 targetIds 批量取关系行拿备注（缺行即无备注）
        Map<Long, String> remarkMap = Optional.ofNullable(
                        friendshipRelationRepository.listFriendshipsByIds(userId, targetIds))
                .orElseGet(Collections::emptyList)
                .stream()
                .filter(rel -> rel != null && rel.getFriendId() != null && rel.getRemark() != null)
                .collect(Collectors.toMap(ImFriendshipPo::getFriendId, ImFriendshipPo::getRemark, (a, b) -> a));

        List<FriendProfileVo> items = records.stream()
                .map(record -> {
                    ImUserDataPo user = userMap.get(record.getTargetId());
                    if (user == null) {
                        return null;
                    }
                    // 拉黑与好友关系解耦，这里未必存在 friendship 行（可拉黑非好友），故传 null 关系
                    return relationshipMapper.toFriendProfile(
                            null, userId, remarkMap.get(record.getTargetId()), user);
                })
                .filter(Objects::nonNull)
                .toList();
        return new BlacklistVo(items);
    }

    @Override
    public BooleanResultVo blockFriend(FriendBlockDto request) {
        if (Objects.equals(request.getFromId(), request.getToId())) {
            throw new MessageException(ResultCode.RELATION_OPERATION_FAILED, "不能拉黑自己");
        }
        String lockKey = LOCK_PREFIX + "block:" + request.getFromId() + ":" + request.getToId();
        Boolean ok = lockExecutor.execute(lockKey, () -> {
            // 幂等：已拉黑再拉黑视为成功，不重复插入
            if (friendshipRelationRepository.findBlacklist(request.getFromId(), request.getToId()) != null) {
                log.debug("好友拉黑命中幂等: event=business.relationship action=block-friend status=idempotent fromId={} toId={}",
                        request.getFromId(), request.getToId());
                return true;
            }
            ImFriendBlacklistPo po = new ImFriendBlacklistPo()
                    .setId(businessRpcClients.getBizIdService().nextFriendshipId())
                    .setUserId(request.getFromId())
                    .setTargetId(request.getToId())
                    .setBlackReason(request.getReason())
                    .setBlackSource(IMBlackSource.MANUAL.getCode());
            // blackUntil 留空 = 永久拉黑；临时拉黑由风控侧写入截止时间
            if (!friendshipRelationRepository.createBlacklist(po)) {
                throw new MessageException(ResultCode.RELATION_OPERATION_FAILED, "拉黑失败");
            }
            return true;
        });
        // 只通知自己（多端同步刷新联系人/黑名单）——拉黑单向，对方不应感知
        notifyBlacklistChanged(request.getFromId(), request.getToId());
        log.info("好友拉黑成功: event=business.relationship action=block-friend status=success fromId={} toId={}",
                request.getFromId(), request.getToId());
        return new BooleanResultVo(Boolean.TRUE.equals(ok));
    }

    @Override
    public BooleanResultVo unblockFriend(FriendBlockDto request) {
        String lockKey = LOCK_PREFIX + "block:" + request.getFromId() + ":" + request.getToId();
        Boolean ok = lockExecutor.execute(lockKey, () -> {
            friendshipRelationRepository.removeBlacklist(request.getFromId(), request.getToId());
            return true;
        });
        notifyBlacklistChanged(request.getFromId(), request.getToId());
        log.info("好友解除拉黑成功: event=business.relationship action=unblock-friend status=success fromId={} toId={}",
                request.getFromId(), request.getToId());
        return new BooleanResultVo(Boolean.TRUE.equals(ok));
    }

    /**
     * 黑名单变更只广播给操作者自己的多端：其余端据此刷新联系人列表与黑名单页。
     * 复用 friend.relation.* 事件族，客户端已有「收到即刷新联系人」的处理。
     */
    private void notifyBlacklistChanged(Long ownerId, Long targetId) {
        try {
            notificationCenter.notify(String.valueOf(ownerId),
                    NotificationEvent.of(NotificationEventType.FRIEND_BLACKLIST_CHANGED)
                            .requestId(ownerId + ":" + targetId + ":" + System.currentTimeMillis())
                            .entity("blacklist", ownerId + ":" + targetId)
                            .actor(ownerId)
                            .target(targetId)
                            .attribute("targetId", targetId)
                            .build());
        } catch (Exception e) {
            // 广播失败不影响拉黑本身，最终一致由下次拉取兜底
            log.warn("黑名单同步通知失败: event=business.relationship action=notify-blacklist-changed status=degraded ownerId={} targetId={} reason={}",
                    ownerId, targetId, e.getMessage());
        }
    }

    /**
     * 建立双向好友关系（幂等）：两向各自判存、缺哪向补哪向。
     *
     * <p>两条插入跨 Dubbo 无本地事务：第二向失败（返回 false 或 RPC 异常）时补偿删除<b>本次</b>新建的第一向，
     * 避免留下单向半成品；已存在的一向不动。
     */
    private void createBidirectionalFriendship(Long userId, Long friendId) {
        boolean forwardExists = friendshipRelationRepository.findFriendship(userId, friendId) != null;
        boolean backwardExists = friendshipRelationRepository.findFriendship(friendId, userId) != null;
        if (forwardExists && backwardExists) {
            return;
        }
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        boolean forwardCreated = false;
        if (!forwardExists) {
            if (!friendshipRelationRepository.createFriendship(newFriendship(userId, friendId, now))) {
                throw new MessageException(ResultCode.RELATION_OPERATION_FAILED, "创建好友关系失败");
            }
            forwardCreated = true;
        }
        if (backwardExists) {
            return;
        }
        boolean backwardCreated;
        try {
            backwardCreated = friendshipRelationRepository.createFriendship(newFriendship(friendId, userId, now));
        } catch (RpcException e) {
            compensateForwardFriendship(forwardCreated, userId, friendId, e.getMessage());
            throw new MessageException(ResultCode.RELATION_OPERATION_FAILED, "创建双向好友关系失败");
        }
        if (!backwardCreated) {
            compensateForwardFriendship(forwardCreated, userId, friendId, "insert returned false");
            throw new MessageException(ResultCode.RELATION_OPERATION_FAILED, "创建双向好友关系失败");
        }
    }

    private ImFriendshipPo newFriendship(Long userId, Long friendId, LocalDateTime now) {
        return new ImFriendshipPo()
                .setId(businessRpcClients.getBizIdService().nextFriendshipId())
                .setUserId(userId)
                .setFriendId(friendId)
                .setRelationStatus((short) 1)
                .setFriendSinceTime(now);
    }

    /** 第二向失败的补偿：只回滚本次新建的第一向；补偿自身失败仅告警（幂等重试可自愈）。 */
    private void compensateForwardFriendship(boolean forwardCreated, Long userId, Long friendId, String reason) {
        if (!forwardCreated) {
            return;
        }
        try {
            friendshipRelationRepository.removeFriendship(userId, friendId);
        } catch (Exception e) {
            log.warn("好友关系补偿删除失败: event=business.relationship action=compensate-friendship status=failed userId={} friendId={} reason={}",
                    userId, friendId, e.getMessage());
            return;
        }
        log.warn("好友关系第二向写入失败已补偿: event=business.relationship action=compensate-friendship status=success userId={} friendId={} reason={}",
                userId, friendId, reason);
    }

    private void notifyFriendRequestCreated(ImFriendshipRequestPo request) {
        notificationCenter.notify(String.valueOf(request.getTargetId()),
                NotificationEvent.of(NotificationEventType.FRIEND_REQUEST_CREATED)
                        .requestId(request.getApplyId())
                        .entity("friend_request", request.getApplyId())
                        .actor(request.getUserId())
                        .target(request.getTargetId())
                        .attribute("applyStatus", Optional.ofNullable(request.getApplyStatus()).orElse((short) 0))
                        .build());
    }

    private void notifyFriendRequestHandled(ImFriendshipRequestPo request, Short status) {
        Map<String, Object> attributes = Map.of(
                "applyStatus", status,
                "accepted", status != null && status == 1
        );
        notificationCenter.notify(String.valueOf(request.getUserId()),
                NotificationEvent.of(NotificationEventType.FRIEND_REQUEST_HANDLED)
                        .requestId(request.getApplyId())
                        .entity("friend_request", request.getApplyId())
                        .actor(request.getTargetId())
                        .target(request.getUserId())
                        .attributes(attributes)
                        .build());
        if (status != null && status == 1) {
            // 双向好友关系已建立 → 两侧联系人列表都应实时刷新（与 delFriend 的双向 removed 对称）
            notifyFriendRelationCreated(request.getUserId(), request.getTargetId());
            notifyFriendRelationCreated(request.getTargetId(), request.getUserId());
        }
    }

    private void notifyFriendRelationCreated(Long ownerId, Long friendId) {
        notificationCenter.notify(String.valueOf(ownerId),
                NotificationEvent.of(NotificationEventType.FRIEND_RELATION_CREATED)
                        .requestId(ownerId + ":" + friendId)
                        .entity("friendship", ownerId + ":" + friendId)
                        .actor(ownerId)
                        .target(friendId)
                        .attribute("friendId", friendId)
                        .build());
    }

    private void notifyFriendRemoved(Long ownerId, Long friendId) {
        notificationCenter.notify(String.valueOf(ownerId),
                NotificationEvent.of(NotificationEventType.FRIEND_RELATION_REMOVED)
                        .requestId(ownerId + ":" + friendId)
                        .entity("friendship", ownerId + ":" + friendId)
                        .actor(ownerId)
                        .target(friendId)
                        .attribute("friendId", friendId)
                        .build());
    }
}
