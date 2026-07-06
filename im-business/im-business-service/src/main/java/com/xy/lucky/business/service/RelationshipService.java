package com.xy.lucky.business.service;

import com.xy.lucky.business.api.dto.relationship.*;
import com.xy.lucky.business.api.vo.common.BooleanResultVo;
import com.xy.lucky.business.api.vo.relationship.*;

/**
 * 关系链服务：入参 API DTO，出参 API VO。
 */
public interface RelationshipService {

    ContactsListVo contacts(Long userId, Long sequence);

    GroupsListVo groups(Long userId);

    NewFriendsListVo newFriends(Long userId);

    FriendProfileVo getFriendInfo(FriendDetailQueryDto request);

    FriendSearchListVo getFriendInfoList(FriendSearchDto request);

    String addFriend(FriendAddDto request);

    void approveFriend(FriendApproveDto request);

    void delFriend(FriendDeleteDto request);

    BooleanResultVo updateFriendRemark(FriendRemarkUpdateDto request);
}
