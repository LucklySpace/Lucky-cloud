package com.xy.lucky.business.domain.mapper;

import com.xy.lucky.business.domain.dto.GroupInviteDto;
import com.xy.lucky.core.enums.IMApproveStatus;
import com.xy.lucky.domain.po.ImGroupInviteRequestPo;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Mappings;
import org.mapstruct.Named;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 群邀请申请映射。
 * `im_group_apply` 一条记录只表达一个待处理的申请单，因此不再复用旧的一对多邀请字段语义。
 */
@Mapper(componentModel = "spring", imports = IMApproveStatus.class)
public interface GroupInviteBeanMapper {

    /**
     * 构建待处理群申请记录。
     */
    @Mappings({
            @Mapping(target = "id", ignore = true),
            @Mapping(target = "applyId", ignore = true),
            @Mapping(source = "groupId", target = "groupId"),
            @Mapping(source = "inviteeId", target = "applyUserId"),
            @Mapping(source = "message", target = "applyReason"),
            @Mapping(source = "verifierId", target = "operatorId"),
            @Mapping(source = "expireTime", target = "expireTime"),
            @Mapping(target = "status", expression = "java((short) IMApproveStatus.PENDING.getCode().intValue())"),
            @Mapping(target = "handleTime", ignore = true),
            @Mapping(target = "handleRemark", ignore = true)
    })
    ImGroupInviteRequestPo toPendingInviteRequestInternal(Long groupId, Long inviteeId, String message,
                                                          Long verifierId, LocalDateTime expireTime);

    /**
     * 群申请记录转业务审批 DTO。
     */
    @Mappings({
            @Mapping(source = "groupId", target = "groupId"),
            @Mapping(source = "applyId", target = "requestId"),
            @Mapping(source = "applyUserId", target = "memberIds", qualifiedByName = "toSingleMemberList"),
            @Mapping(source = "applyReason", target = "message"),
            @Mapping(source = "operatorId", target = "verifierId"),
            @Mapping(source = "status", target = "approveStatus", qualifiedByName = "shortToInteger"),
            @Mapping(target = "userId", ignore = true),
            @Mapping(target = "type", ignore = true),
            @Mapping(target = "groupName", ignore = true),
            @Mapping(target = "inviterId", ignore = true),
            @Mapping(target = "addSource", ignore = true),
            @Mapping(target = "verifierStatus", ignore = true)
    })
    GroupInviteDto toGroupInviteDto(ImGroupInviteRequestPo requestPo);

    @Named("toSingleMemberList")
    default List<Long> toSingleMemberList(Long userId) {
        return userId == null ? List.of() : List.of(userId);
    }

    @Named("shortToInteger")
    default Integer shortToInteger(Short value) {
        return value == null ? null : value.intValue();
    }
}
