package com.xy.lucky.business.service.impl;

import com.xy.lucky.business.api.dto.relationship.*;
import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.business.api.vo.common.BooleanResultVo;
import com.xy.lucky.business.api.vo.relationship.*;
import com.xy.lucky.business.common.LockExecutor;
import com.xy.lucky.business.config.BusinessRpcClients;
import com.xy.lucky.business.domain.mapper.RelationshipMapper;
import com.xy.lucky.business.domain.mapper.UserMapper;
import com.xy.lucky.business.exception.MessageException;
import com.xy.lucky.business.repository.friendship.FriendshipRelationRepository;
import com.xy.lucky.business.service.FriendAliasService;
import com.xy.lucky.business.notification.NotificationCenter;
import com.xy.lucky.business.notification.NotificationEvent;
import com.xy.lucky.business.notification.NotificationEventType;
import com.xy.lucky.business.service.GroupViewAssembler;
import com.xy.lucky.business.service.RelationshipService;
import com.xy.lucky.domain.po.ImFriendshipPo;
import com.xy.lucky.domain.po.ImFriendshipRequestPo;
import com.xy.lucky.domain.po.ImGroupPo;
import com.xy.lucky.domain.po.ImUserDataPo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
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
    private final FriendAliasService friendAliasService;
    private final NotificationCenter notificationCenter;
    private final BusinessRpcClients businessRpcClients;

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
        Map<Long, String> aliasMap = friendAliasService.batchGetAliases(userId, friendIds);

        List<FriendProfileVo> list = relations.stream()
                .map(rel -> {
                    ImUserDataPo user = userMap.get(rel.getFriendId());
                    if (user == null) {
                        return null;
                    }
                    return relationshipMapper.toFriendProfile(rel, userId, aliasMap.get(rel.getFriendId()), user);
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
        List<GroupSummaryVo> summaries = groupViewAssembler.toGroupSummaryVos(groups);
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
        boolean isFriend = friendshipRelationRepository.findFriendship(ownerId, toId) != null;
        Integer flag = isFriend ? 1 : 0;
        String alias = isFriend ? friendAliasService.getAlias(ownerId, toId) : null;
        return relationshipMapper.toFriendProfile(ownerId, toId, flag, alias, userData);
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
            return String.valueOf(applyId);
        });
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void approveFriend(FriendApproveDto request) {
        String lockKey = LOCK_PREFIX + "approve:" + request.getId();
        lockExecutor.execute(lockKey, () -> {
            ImFriendshipRequestPo friendshipRequest = Optional.ofNullable(
                            friendshipRelationRepository.findFriendshipRequestByApplyId(request.getId()))
                    .orElseThrow(() -> new MessageException(ResultCode.RELATION_FRIEND_NOT_FOUND, "好友请求不存在"));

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
                if (friendshipRelationRepository.findFriendship(friendshipRequest.getUserId(), friendshipRequest.getTargetId()) == null) {
                    createBidirectionalFriendship(friendshipRequest.getUserId(), friendshipRequest.getTargetId());
                }
            }
            if (!friendshipRelationRepository.modifyFriendshipRequestStatus(request.getId(), status)) {
                throw new MessageException(ResultCode.RELATION_OPERATION_FAILED, "好友请求状态更新失败");
            }
            notifyFriendRequestHandled(friendshipRequest, status);
        });
    }

    @Override
    public void delFriend(FriendDeleteDto request) {
        String lockKey = LOCK_PREFIX + "delete:" + request.getFromId() + ":" + request.getToId();
        lockExecutor.execute(lockKey, () -> {
            friendshipRelationRepository.removeFriendship(request.getFromId(), request.getToId());
            friendshipRelationRepository.removeFriendship(request.getToId(), request.getFromId());
            friendAliasService.removeAlias(request.getFromId(), request.getToId());
            notifyFriendRemoved(request.getFromId(), request.getToId());
            notifyFriendRemoved(request.getToId(), request.getFromId());
        });
    }

    @Override
    public BooleanResultVo updateFriendRemark(FriendRemarkUpdateDto request) {
        String lockKey = LOCK_PREFIX + "remark:" + request.getFromId() + ":" + request.getToId();
        Boolean ok = lockExecutor.execute(lockKey, () -> {
            if (friendshipRelationRepository.findFriendship(request.getFromId(), request.getToId()) == null) {
                throw new MessageException(ResultCode.RELATION_NOT_FRIEND, "对方不是您的好友");
            }
            friendAliasService.saveAlias(request.getFromId(), request.getToId(), request.getRemark());
            return true;
        });
        return new BooleanResultVo(Boolean.TRUE.equals(ok));
    }

    private void createBidirectionalFriendship(Long userId, Long friendId) {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        ImFriendshipPo a = new ImFriendshipPo()
                .setId(businessRpcClients.getBizIdService().nextFriendshipId())
                .setUserId(userId)
                .setFriendId(friendId)
                .setRelationStatus((short) 1)
                .setFriendSinceTime(now);
        ImFriendshipPo b = new ImFriendshipPo()
                .setId(businessRpcClients.getBizIdService().nextFriendshipId())
                .setUserId(friendId)
                .setFriendId(userId)
                .setRelationStatus((short) 1)
                .setFriendSinceTime(now);
        boolean firstCreated = friendshipRelationRepository.createFriendship(a);
        if (!firstCreated) {
            throw new MessageException(ResultCode.RELATION_OPERATION_FAILED, "创建好友关系失败");
        }
        boolean secondCreated = friendshipRelationRepository.createFriendship(b);
        if (!secondCreated) {
            friendshipRelationRepository.removeFriendship(userId, friendId);
            throw new MessageException(ResultCode.RELATION_OPERATION_FAILED, "创建双向好友关系失败");
        }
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
