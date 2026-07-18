package com.xy.lucky.business.domain.mapper;

import com.xy.lucky.business.api.dto.group.GroupDto;
import com.xy.lucky.business.api.dto.group.GroupInviteDto;
import com.xy.lucky.business.api.dto.group.GroupMemberDto;
import com.xy.lucky.business.api.vo.common.BooleanResultVo;
import com.xy.lucky.business.api.vo.group.GroupDetailVo;
import com.xy.lucky.business.api.vo.group.GroupInviteRequestItemVo;
import com.xy.lucky.business.api.vo.group.GroupInviteRequestListVo;
import com.xy.lucky.business.api.vo.group.GroupMemberItemVo;
import com.xy.lucky.business.api.vo.group.GroupMembersMapVo;
import com.xy.lucky.business.api.vo.group.GroupTextResultVo;
import com.xy.lucky.business.api.vo.relationship.GroupSummaryVo;
import com.xy.lucky.core.enums.IMApproveStatus;
import com.xy.lucky.domain.po.ImGroupInviteRequestPo;
import com.xy.lucky.domain.po.ImGroupMemberPo;
import com.xy.lucky.domain.po.ImGroupPo;
import com.xy.lucky.domain.po.ImUserDataPo;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Mappings;
import org.mapstruct.Named;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 群组：资料、成员、邀请/入群申请 PO ↔ API。
 */
@Mapper(componentModel = "spring", uses = MappingConverters.class, imports = IMApproveStatus.class)
public interface GroupMapper {

    @Mappings({
            @Mapping(source = "userId", target = "ownerId"),
            @Mapping(source = "avatar", target = "groupAvatar")
    })
    ImGroupPo toImGroupPo(GroupDto request);

    @Mappings({
            @Mapping(source = "ownerId", target = "ownerId"),
            @Mapping(source = "groupAvatar", target = "groupAvatar"),
            @Mapping(source = "groupRemark", target = "notification"),
            @Mapping(target = "createTime", source = "lastMessageTime", qualifiedByName = "localDateTimeToEpochMilli"),

    })
    GroupDetailVo toGroupDetailVo(ImGroupPo group);

    @Mappings({
            @Mapping(target = "avatar", source = "groupAvatar"),
            @Mapping(target = "applyJoinType", source = "joinType"),
            @Mapping(target = "mute", source = "muteAll"),
            @Mapping(target = "notification", source = "notification")
    })
    GroupSummaryVo toGroupSummaryVo(GroupDetailVo detail);

    @Mappings({
            @Mapping(target = "userId", source = "member.userId"),
            @Mapping(target = "name", source = "user.nickname"),
            @Mapping(target = "avatar", source = "user.avatar"),
            @Mapping(target = "gender", source = "user.gender", qualifiedByName = "shortToInteger"),
            @Mapping(target = "location", source = "user.location"),
            @Mapping(target = "selfSignature", source = "user.selfSignature"),
            @Mapping(target = "birthday", source = "user.birthday", qualifiedByName = "localDateToString"),
            @Mapping(target = "role", source = "member.groupRole", qualifiedByName = "schemaRoleToBusinessRole"),
            @Mapping(target = "mute", source = "mute"),
            @Mapping(target = "groupNickname", source = "member.groupNickname"),
            // 好友备注由调用方按「请求者」回填：逐个请求者各不相同且私有，无法由 member/user 映射得出
            @Mapping(target = "friendRemark", ignore = true),
            @Mapping(target = "joinType", source = "member.joinSource")
    })
    GroupMemberItemVo toMemberItem(ImGroupMemberPo member, ImUserDataPo user, Integer mute);

    @Mappings({
            @Mapping(source = "targetUserId", target = "userId"),
            @Mapping(source = "groupNickname", target = "groupNickname"),
            @Mapping(source = "role", target = "groupRole", qualifiedByName = "businessRoleToSchemaRole")
    })
    ImGroupMemberPo toImGroupMemberPo(GroupMemberDto request);

    @Mappings({
            @Mapping(target = "id", ignore = true),
            @Mapping(target = "applyId", ignore = true),
            @Mapping(source = "groupId", target = "groupId"),
            @Mapping(source = "inviteeId", target = "applyUserId"),
            @Mapping(source = "message", target = "applyReason"),
            @Mapping(source = "verifierId", target = "operatorId"),
            @Mapping(source = "expireTime", target = "expireTime"),
            @Mapping(target = "inviteStatus", expression = "java((short) IMApproveStatus.PENDING.getCode().intValue())"),
            @Mapping(target = "handleTime", ignore = true),
            @Mapping(target = "handleRemark", ignore = true)
    })
    ImGroupInviteRequestPo toPendingInviteRequest(Long groupId, Long inviteeId, String message,
                                                  Long verifierId, LocalDateTime expireTime);

    @Mappings({
            @Mapping(target = "requestId", source = "request.applyId"),
            @Mapping(target = "groupId", source = "request.groupId"),
            @Mapping(target = "applyUserId", source = "request.applyUserId"),
            @Mapping(target = "message", source = "request.applyReason"),
            @Mapping(target = "approveStatus", source = "request.inviteStatus", qualifiedByName = "shortToInteger"),
            @Mapping(target = "createTime", source = "request.createTime", qualifiedByName = "localDateTimeToEpochMilli"),
            @Mapping(target = "handleTime", source = "request.handleTime", qualifiedByName = "localDateTimeToEpochMilli"),
            @Mapping(target = "applyUserName", source = "user.nickname"),
            @Mapping(target = "applyUserAvatar", source = "user.avatar")
    })
    GroupInviteRequestItemVo toInviteItem(ImGroupInviteRequestPo request, ImUserDataPo user);

    default GroupTextResultVo toTextResult(String value) {
        return new GroupTextResultVo(value);
    }

    default BooleanResultVo toBooleanResult(Boolean value) {
        return new BooleanResultVo(Boolean.TRUE.equals(value));
    }

    default GroupMembersMapVo toMembersMapVo(Map<Long, GroupMemberItemVo> raw) {
        if (raw == null || raw.isEmpty()) {
            return GroupMembersMapVo.empty();
        }
        return new GroupMembersMapVo(new LinkedHashMap<>(raw));
    }

    default GroupInviteRequestListVo toInviteListVo(List<GroupInviteRequestItemVo> list) {
        if (list == null || list.isEmpty()) {
            return GroupInviteRequestListVo.empty();
        }
        return new GroupInviteRequestListVo().setItems(list);
    }

    @Named("businessRoleToSchemaRole")
    default Short businessRoleToSchemaRole(Integer businessRole) {
        if (businessRole == null) {
            return null;
        }
        return switch (businessRole) {
            case 0 -> 1;
            case 1 -> 2;
            case 2 -> 0;
            default -> 0;
        };
    }

    @Named("toSingleMemberList")
    default List<Long> toSingleMemberList(Long userId) {
        return userId == null ? List.of() : List.of(userId);
    }
}
