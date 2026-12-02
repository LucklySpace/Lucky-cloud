package com.xy.lucky.business.domain.mapper;

import com.xy.lucky.business.api.dto.relationship.FriendAddDto;
import com.xy.lucky.business.api.vo.relationship.ContactsListVo;
import com.xy.lucky.business.api.vo.relationship.FriendProfileVo;
import com.xy.lucky.business.api.vo.relationship.FriendSearchListVo;
import com.xy.lucky.business.api.vo.relationship.FriendshipRequestVo;
import com.xy.lucky.business.api.vo.relationship.GroupSummaryVo;
import com.xy.lucky.business.api.vo.relationship.GroupsListVo;
import com.xy.lucky.business.api.vo.relationship.NewFriendsListVo;
import com.xy.lucky.business.api.vo.group.GroupDetailVo;
import com.xy.lucky.domain.po.ImFriendshipPo;
import com.xy.lucky.domain.po.ImFriendshipRequestPo;
import com.xy.lucky.domain.po.ImUserDataPo;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Mappings;

import java.util.List;

/**
 * 关系链：好友/申请 PO ↔ API，以及列表响应包装。
 */
@Mapper(componentModel = "spring", uses = MappingConverters.class)
public interface RelationshipMapper {

    @Mappings({
            @Mapping(target = "userId", source = "ownerId"),
            @Mapping(target = "friendId", source = "relation.friendId"),
            @Mapping(target = "flag", constant = "1"),
            @Mapping(target = "remark", source = "remark"),
            @Mapping(target = "name", source = "user.nickname"),
            @Mapping(target = "avatar", source = "user.avatar"),
            @Mapping(target = "gender", source = "user.gender", qualifiedByName = "shortToInteger"),
            @Mapping(target = "location", source = "user.location"),
            @Mapping(target = "selfSignature", source = "user.selfSignature"),
            @Mapping(target = "birthday", source = "user.birthday", qualifiedByName = "localDateToString"),
            @Mapping(target = "isBlacklisted", ignore = true),
            // 增量游标：关系行 update_time 的 epoch 毫秒，与 contacts(userId, sequence) 的过滤口径一致
            @Mapping(target = "sequence", source = "relation.updateTime", qualifiedByName = "localDateTimeToEpochMilli")
    })
    FriendProfileVo toFriendProfile(ImFriendshipPo relation, Long ownerId, String remark, ImUserDataPo user);

    @Mappings({
            @Mapping(target = "userId", source = "ownerId"),
            @Mapping(target = "friendId", source = "toId"),
            @Mapping(target = "flag", source = "flag"),
            @Mapping(target = "remark", source = "remark"),
            @Mapping(target = "name", source = "user.nickname"),
            @Mapping(target = "avatar", source = "user.avatar"),
            @Mapping(target = "gender", source = "user.gender", qualifiedByName = "shortToInteger"),
            @Mapping(target = "location", source = "user.location"),
            @Mapping(target = "selfSignature", source = "user.selfSignature"),
            @Mapping(target = "birthday", source = "user.birthday", qualifiedByName = "localDateToString"),
            @Mapping(target = "isBlacklisted", ignore = true),
            @Mapping(target = "sequence", ignore = true)
    })
    FriendProfileVo toFriendProfile(Long ownerId, Long toId, Integer flag, String remark, ImUserDataPo user);

    @Mappings({
            @Mapping(target = "id", source = "request.applyId"),
            @Mapping(target = "fromId", source = "request.userId"),
            @Mapping(target = "toId", source = "request.targetId"),
            @Mapping(target = "message", source = "request.applyReason"),
            @Mapping(target = "approveStatus", source = "request.applyStatus", qualifiedByName = "shortToInteger"),
            @Mapping(target = "createTime", source = "request.createTime", qualifiedByName = "localDateTimeToEpochMilli"),
            @Mapping(target = "name", source = "user.nickname"),
            @Mapping(target = "avatar", source = "user.avatar")
    })
    FriendshipRequestVo toFriendshipRequest(ImFriendshipRequestPo request, ImUserDataPo user);

    @Mappings({
            @Mapping(target = "id", ignore = true),
            @Mapping(target = "applyId", ignore = true),
            @Mapping(target = "userId", source = "fromId"),
            @Mapping(target = "targetId", source = "toId"),
            @Mapping(target = "applyReason", source = "message"),
            @Mapping(target = "applyStatus", constant = "0"),
            @Mapping(target = "expireTime", ignore = true),
            @Mapping(target = "createTime", ignore = true),
            @Mapping(target = "updateTime", ignore = true)
    })
    ImFriendshipRequestPo toNewFriendRequestPo(FriendAddDto dto);

    default ContactsListVo toContactsListVo(List<FriendProfileVo> list) {
        return new ContactsListVo(list == null ? List.of() : list);
    }

    default GroupsListVo toGroupsListVo(List<GroupSummaryVo> list) {
        return new GroupsListVo(list == null ? List.of() : list);
    }

    default NewFriendsListVo toNewFriendsListVo(List<FriendshipRequestVo> list) {
        return new NewFriendsListVo(list == null ? List.of() : list);
    }

    default FriendSearchListVo toFriendSearchListVo(List<FriendProfileVo> list) {
        return new FriendSearchListVo(list == null ? List.of() : list);
    }
}
