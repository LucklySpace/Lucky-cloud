package com.xy.lucky.business.repository.friendship;

import com.xy.lucky.domain.po.ImFriendshipPo;
import com.xy.lucky.domain.po.ImFriendshipRequestPo;
import com.xy.lucky.domain.po.ImGroupPo;
import com.xy.lucky.domain.po.ImUserDataPo;
import com.xy.lucky.rpc.api.database.friend.ImFriendshipDubboService;
import com.xy.lucky.rpc.api.database.friend.ImFriendshipRequestDubboService;
import com.xy.lucky.rpc.api.database.group.ImGroupDubboService;
import com.xy.lucky.rpc.api.database.user.ImUserDataDubboService;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * {@link FriendshipRelationRepository} 默认实现。
 */
@Repository
public class FriendshipRelationRepositoryImpl implements FriendshipRelationRepository {

    @DubboReference
    private ImFriendshipDubboService friendshipDubboService;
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
    public boolean removeFriendship(Long userId, Long friendId) {
        return Boolean.TRUE.equals(friendshipDubboService.removeOne(userId, friendId));
    }

    @Override
    public boolean createFriendship(ImFriendshipPo po) {
        return Boolean.TRUE.equals(friendshipDubboService.create(po));
    }

    @Override
    public ImFriendshipRequestPo findFriendshipRequestByPrimaryKey(Long id) {
        return friendshipRequestDubboService.queryOne(id);
    }

    @Override
    public boolean createFriendshipRequest(ImFriendshipRequestPo po) {
        return Boolean.TRUE.equals(friendshipRequestDubboService.create(po));
    }

    @Override
    public void modifyFriendshipRequestStatus(Long id, Short status) {
        friendshipRequestDubboService.modifyStatus(id, status);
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
