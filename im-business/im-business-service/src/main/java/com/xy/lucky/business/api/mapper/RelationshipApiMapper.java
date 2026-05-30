package com.xy.lucky.business.api.mapper;

import com.xy.lucky.business.api.dto.relationship.FriendAddDto;
import com.xy.lucky.business.api.dto.relationship.FriendApproveDto;
import com.xy.lucky.business.api.dto.relationship.FriendDeleteDto;
import com.xy.lucky.business.api.dto.relationship.FriendDetailQueryDto;
import com.xy.lucky.business.api.dto.relationship.FriendRemarkUpdateDto;
import com.xy.lucky.business.api.dto.relationship.FriendSearchDto;
import com.xy.lucky.business.api.vo.relationship.ContactsListVo;
import com.xy.lucky.business.api.vo.relationship.FriendProfileVo;
import com.xy.lucky.business.api.vo.relationship.FriendSearchListVo;
import com.xy.lucky.business.api.vo.relationship.FriendshipRequestVo;
import com.xy.lucky.business.api.vo.relationship.GroupSummaryVo;
import com.xy.lucky.business.api.vo.relationship.GroupsListVo;
import com.xy.lucky.business.api.vo.relationship.NewFriendsListVo;
import com.xy.lucky.business.domain.dto.FriendDto;
import com.xy.lucky.business.domain.dto.FriendRequestDto;
import com.xy.lucky.business.domain.vo.FriendVo;
import com.xy.lucky.business.domain.vo.GroupVo;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 关系链 API 与领域 DTO/VO 的装配器。
 */
@Component
public class RelationshipApiMapper {

    public FriendDto toFriendDto(FriendDetailQueryDto request) {
        return new FriendDto().setFromId(request.getFromId()).setToId(request.getToId());
    }

    public FriendDto toFriendDto(FriendSearchDto request) {
        return new FriendDto().setKeyword(request.getKeyword());
    }

    public FriendRequestDto toFriendRequestDto(FriendAddDto request) {
        return new FriendRequestDto()
                .setFromId(request.getFromId())
                .setToId(request.getToId())
                .setMessage(request.getMessage());
    }

    public FriendRequestDto toFriendRequestDto(FriendApproveDto request) {
        return new FriendRequestDto()
                .setId(request.getId())
                .setApproveStatus(request.getApproveStatus());
    }

    public FriendDto toFriendDto(FriendDeleteDto request) {
        return new FriendDto().setFromId(request.getFromId()).setToId(request.getToId());
    }

    public FriendDto toFriendDto(FriendRemarkUpdateDto request) {
        return new FriendDto()
                .setFromId(request.getFromId())
                .setToId(request.getToId())
                .setRemark(request.getRemark());
    }

    public FriendProfileVo toFriendProfileVo(FriendVo vo) {
        if (vo == null) {
            return new FriendProfileVo();
        }
        return new FriendProfileVo()
                .setUserId(vo.getUserId())
                .setFriendId(vo.getFriendId())
                .setName(vo.getName())
                .setAlias(vo.getAlias())
                .setAvatar(vo.getAvatar())
                .setGender(vo.getGender())
                .setLocation(vo.getLocation())
                .setBlack(vo.getBlack())
                .setFlag(vo.getFlag())
                .setBirthDay(vo.getBirthDay())
                .setSelfSignature(vo.getSelfSignature())
                .setSequence(vo.getSequence());
    }

    public FriendshipRequestVo toFriendshipRequestVo(com.xy.lucky.business.domain.vo.FriendshipRequestVo vo) {
        if (vo == null) {
            return new FriendshipRequestVo();
        }
        return new FriendshipRequestVo()
                .setId(vo.getId())
                .setFromId(vo.getFromId())
                .setToId(vo.getToId())
                .setName(vo.getName())
                .setAvatar(vo.getAvatar())
                .setMessage(vo.getMessage())
                .setCreateTime(vo.getCreateTime())
                .setApproveStatus(vo.getApproveStatus());
    }

    public GroupSummaryVo toGroupSummaryVo(GroupVo vo) {
        if (vo == null) {
            return new GroupSummaryVo();
        }
        return new GroupSummaryVo()
                .setGroupId(vo.getGroupId())
                .setOwnerId(vo.getOwnerId())
                .setGroupType(vo.getGroupType())
                .setGroupName(vo.getGroupName())
                .setStatus(vo.getStatus())
                .setMute(vo.getMute())
                .setApplyJoinType(vo.getApplyJoinType())
                .setAvatar(vo.getAvatar())
                .setMemberCount(vo.getMemberCount())
                .setIntroduction(vo.getIntroduction())
                .setNotification(vo.getNotification());
    }

    public ContactsListVo toContactsListVo(List<?> raw) {
        if (raw == null) {
            return new ContactsListVo(List.of());
        }
        List<FriendProfileVo> items = raw.stream()
                .filter(Objects::nonNull)
                .filter(FriendVo.class::isInstance)
                .map(o -> toFriendProfileVo((FriendVo) o))
                .collect(Collectors.toList());
        return new ContactsListVo(items);
    }

    public GroupsListVo toGroupsListVo(List<?> raw) {
        if (raw == null) {
            return new GroupsListVo(List.of());
        }
        List<GroupSummaryVo> items = raw.stream()
                .filter(Objects::nonNull)
                .filter(GroupVo.class::isInstance)
                .map(o -> toGroupSummaryVo((GroupVo) o))
                .collect(Collectors.toList());
        return new GroupsListVo(items);
    }

    public NewFriendsListVo toNewFriendsListVo(List<?> raw) {
        if (raw == null) {
            return new NewFriendsListVo(List.of());
        }
        List<FriendshipRequestVo> items = raw.stream()
                .filter(Objects::nonNull)
                .filter(com.xy.lucky.business.domain.vo.FriendshipRequestVo.class::isInstance)
                .map(o -> toFriendshipRequestVo((com.xy.lucky.business.domain.vo.FriendshipRequestVo) o))
                .collect(Collectors.toList());
        return new NewFriendsListVo(items);
    }

    public FriendSearchListVo toFriendSearchListVo(List<?> raw) {
        if (raw == null) {
            return new FriendSearchListVo(List.of());
        }
        List<FriendProfileVo> items = raw.stream()
                .filter(Objects::nonNull)
                .filter(FriendVo.class::isInstance)
                .map(o -> toFriendProfileVo((FriendVo) o))
                .collect(Collectors.toList());
        return new FriendSearchListVo(items);
    }
}
