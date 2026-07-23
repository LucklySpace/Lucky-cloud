package com.xy.lucky.system.function.relationship.service;

import com.xy.lucky.system.framework.common.service.AdminPageSupport;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.domain.po.ImFriendshipPo;
import com.xy.lucky.domain.po.ImFriendshipRequestPo;
import com.xy.lucky.system.function.relationship.dto.FriendRequestHandleRequest;
import com.xy.lucky.system.function.relationship.dto.FriendRequestQuery;
import com.xy.lucky.system.function.relationship.dto.RelationshipQuery;
import com.xy.lucky.system.function.relationship.mapper.ImFriendshipAdminMapper;
import com.xy.lucky.system.function.relationship.mapper.ImFriendshipRequestAdminMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ImRelationshipAdminService {

    private final ImFriendshipAdminMapper friendshipMapper;
    private final ImFriendshipRequestAdminMapper friendshipRequestMapper;

    public Page<ImFriendshipPo> pageFriendships(RelationshipQuery query) {
        QueryWrapper<ImFriendshipPo> wrapper = new QueryWrapper<ImFriendshipPo>()
                .eq(query.userId() != null, "user_id", query.userId())
                .eq(query.friendId() != null, "friend_id", query.friendId())
                .eq(query.status() != null, "relation_status", query.status())
                .orderByDesc("friend_since_time");
        return AdminPageSupport.page(friendshipMapper, wrapper, query);
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean updateFriendship(ImFriendshipPo request) {
        return request.getId() == null ? friendshipMapper.insert(request) > 0 : friendshipMapper.updateById(request) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteFriendship(Long id) {
        return friendshipMapper.deleteById(id) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteFriendships(List<Long> ids) {
        return friendshipMapper.deleteBatchIds(ids) > 0;
    }

    public Page<ImFriendshipRequestPo> pageFriendRequests(FriendRequestQuery query) {
        QueryWrapper<ImFriendshipRequestPo> wrapper = new QueryWrapper<ImFriendshipRequestPo>()
                .eq(query.userId() != null, "user_id", query.userId())
                .eq(query.targetId() != null, "target_id", query.targetId())
                .eq(query.status() != null, "apply_status", query.status())
                .orderByDesc("create_time");
        return AdminPageSupport.page(friendshipRequestMapper, wrapper, query);
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean handleFriendRequest(FriendRequestHandleRequest request) {
        ImFriendshipRequestPo po = friendshipRequestMapper.selectById(request.id());
        if (po == null) {
            throw new IllegalArgumentException("好友申请不存在");
        }
        po.setApplyStatus(request.status());
        po.setHandleId(request.operatorId());
        po.setHandleRemark(request.remark());
        po.setHandleTime(LocalDateTime.now());
        return friendshipRequestMapper.updateById(po) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteFriendRequest(Long id) {
        return friendshipRequestMapper.deleteById(id) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteFriendRequests(List<Long> ids) {
        return friendshipRequestMapper.deleteBatchIds(ids) > 0;
    }
}
