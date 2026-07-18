package com.xy.lucky.business.repository.friendship;

import com.xy.lucky.domain.po.ImFriendBlacklistPo;
import com.xy.lucky.domain.po.ImFriendshipPo;
import com.xy.lucky.domain.po.ImFriendshipRequestPo;
import com.xy.lucky.domain.po.ImGroupPo;
import com.xy.lucky.domain.po.ImUserDataPo;
import com.xy.lucky.rpc.api.database.friend.ImFriendBlacklistDubboService;
import com.xy.lucky.rpc.api.database.friend.ImFriendshipDubboService;
import com.xy.lucky.rpc.api.database.friend.ImFriendshipRequestDubboService;
import com.xy.lucky.rpc.api.database.group.ImGroupDubboService;
import com.xy.lucky.rpc.api.database.user.ImUserDataDubboService;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.stereotype.Repository;
import org.springframework.util.CollectionUtils;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * {@link FriendshipRelationRepository} 默认实现。
 */
@Repository
public class FriendshipRelationRepositoryImpl implements FriendshipRelationRepository {

    @DubboReference
    private ImFriendshipDubboService friendshipDubboService;
    @DubboReference
    private ImFriendBlacklistDubboService friendBlacklistDubboService;
    @DubboReference
    private ImFriendshipRequestDubboService friendshipRequestDubboService;
    @DubboReference
    private ImUserDataDubboService userDataDubboService;
    @DubboReference
    private ImGroupDubboService groupDubboService;

    @Override
    public List<ImFriendshipPo> listFriendships(Long userId, Long sequence) {
        return friendshipDubboService.queryList(userId, sequence);
    }

    @Override
    public List<ImFriendshipRequestPo> listFriendshipRequests(Long userId, Long sequence) {
        return friendshipRequestDubboService.queryList(userId, sequence);
    }

    @Override
    public ImFriendshipPo findFriendship(Long userId, Long friendId) {
        return friendshipDubboService.queryOne(userId, friendId);
    }

    @Override
    public List<ImFriendshipPo> listFriendshipsByIds(Long userId, List<Long> friendIds) {
        if (CollectionUtils.isEmpty(friendIds)) {
            return Collections.emptyList();
        }
        return friendshipDubboService.queryListByIds(userId, friendIds);
    }

    @Override
    public boolean updateFriendRemark(Long userId, Long friendId, String remark) {
        return Boolean.TRUE.equals(friendshipDubboService.updateRemark(userId, friendId, remark));
    }

    @Override
    public boolean removeFriendship(Long userId, Long friendId) {
        return Boolean.TRUE.equals(friendshipDubboService.removeOne(userId, friendId));
    }

    @Override
    public boolean createFriendship(ImFriendshipPo po) {
        return Boolean.TRUE.equals(friendshipDubboService.create(po));
    }

    // ==================== 黑名单 ====================

    @Override
    public List<ImFriendBlacklistPo> listBlacklist(Long userId) {
        List<ImFriendBlacklistPo> list = friendBlacklistDubboService.queryList(userId);
        return list == null ? List.of() : list;
    }

    @Override
    public ImFriendBlacklistPo findBlacklist(Long userId, Long targetId) {
        return friendBlacklistDubboService.queryOne(userId, targetId);
    }

    @Override
    public List<Long> listBlockedIds(Long userId, List<Long> targetIds) {
        if (CollectionUtils.isEmpty(targetIds)) {
            return List.of();
        }
        List<Long> ids = friendBlacklistDubboService.queryBlockedIds(userId, targetIds);
        return ids == null ? List.of() : ids;
    }

    @Override
    public boolean createBlacklist(ImFriendBlacklistPo po) {
        return Boolean.TRUE.equals(friendBlacklistDubboService.create(po));
    }

    @Override
    public boolean removeBlacklist(Long userId, Long targetId) {
        return Boolean.TRUE.equals(friendBlacklistDubboService.removeOne(userId, targetId));
    }

    @Override
    public ImFriendshipRequestPo findFriendshipRequestByApplyId(Long applyId) {
        return friendshipRequestDubboService.queryOne(applyId);
    }

    @Override
    public ImFriendshipRequestPo findPendingFriendRequest(Long fromId, Long toId) {
        if (fromId == null || toId == null) {
            return null;
        }
        List<ImFriendshipRequestPo> requests = friendshipRequestDubboService.queryList(toId, null);
        if (CollectionUtils.isEmpty(requests)) {
            return null;
        }
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        return requests.stream()
                .filter(Objects::nonNull)
                .filter(req -> Objects.equals(req.getUserId(), fromId))
                .filter(req -> req.getApplyStatus() != null && req.getApplyStatus() == 0)
                .filter(req -> req.getExpireTime() == null || req.getExpireTime().isAfter(now))
                .findFirst()
                .orElse(null);
    }

    @Override
    public boolean createFriendshipRequest(ImFriendshipRequestPo po) {
        return Boolean.TRUE.equals(friendshipRequestDubboService.create(po));
    }

    @Override
    public boolean modifyFriendshipRequestStatus(Long id, Short status) {
        return Boolean.TRUE.equals(friendshipRequestDubboService.modifyStatus(id, status));
    }

    @Override
    public List<ImGroupPo> listGroupsByUser(Long userId) {
        return groupDubboService.queryList(userId);
    }

    @Override
    public ImUserDataPo findUserData(Long userId) {
        return userDataDubboService.queryOne(userId);
    }

    @Override
    public List<ImUserDataPo> listUserDataByIds(List<Long> userIds) {
        return userDataDubboService.queryListByIds(userIds);
    }

    @Override
    public List<ImUserDataPo> searchUserDataByKeyword(String keyword) {
        return userDataDubboService.queryByKeyword(keyword);
    }
}
