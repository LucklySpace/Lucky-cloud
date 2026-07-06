package com.xy.lucky.business.service;

import com.xy.lucky.business.api.dto.group.*;
import com.xy.lucky.business.api.vo.common.BooleanResultVo;
import com.xy.lucky.business.api.vo.group.GroupDetailVo;
import com.xy.lucky.business.api.vo.group.GroupInviteRequestListVo;
import com.xy.lucky.business.api.vo.group.GroupMembersMapVo;
import com.xy.lucky.business.api.vo.group.GroupTextResultVo;

/**
 * 群组服务：入参 API DTO，出参 API VO。
 */
public interface GroupService {

    GroupMembersMapVo getGroupMembers(GroupDto request);

    void quitGroup(GroupDto request);

    GroupTextResultVo createGroup(GroupCreateDto request);

    GroupTextResultVo inviteMembersToGroup(GroupInviteMembersDto request);

    GroupDetailVo groupInfo(GroupDto request);

    BooleanResultVo updateGroupInfo(GroupDto request);

    GroupTextResultVo approveGroupInvite(GroupInviteDto request);

    GroupInviteRequestListVo listGroupInviteRequests(GroupInviteListQueryDto request);

    BooleanResultVo updateGroupMember(GroupMemberDto request);

    void kickMember(GroupMemberDto request);

    void setAdmin(GroupMemberDto request);

    void transferOwner(GroupMemberDto request);

    void setJoinMode(GroupDto request);

    void muteMember(GroupMemberDto request);

    void muteAll(GroupDto request);

    void dismissGroup(GroupDto request);

    void setAnnouncement(GroupDto request);
}
