package com.xy.lucky.business.domain.mapper;

import com.xy.lucky.business.domain.dto.GroupMemberDto;
import com.xy.lucky.business.domain.vo.GroupMemberVo;
import com.xy.lucky.domain.po.ImGroupMemberPo;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Mappings;
import org.mapstruct.Named;

import java.util.List;

/**
 * 群成员相关实体映射
 */
@Mapper(componentModel = "spring")
public interface GroupMemberBeanMapper {

    /**
     * ImGroupMemberPo -> GroupMemberVo
     */
    @Mappings({
            @Mapping(source = "userId", target = "userId"),
            @Mapping(source = "nicknameIngroup", target = "alias"),
            @Mapping(source = "groupRole", target = "role", qualifiedByName = "schemaRoleToBusinessRole"),
            @Mapping(target = "mute", ignore = true),
            @Mapping(source = "joinSource", target = "joinType")
    })
    GroupMemberVo toGroupMemberVo(ImGroupMemberPo imGroupMemberPo);

    /**
     * GroupMemberDto -> ImGroupMemberPo
     */
    @Mappings({
            @Mapping(source = "targetUserId", target = "userId"),
            @Mapping(source = "alias", target = "nicknameIngroup"),
            @Mapping(source = "role", target = "groupRole", qualifiedByName = "businessRoleToSchemaRole")
    })
    ImGroupMemberPo toImGroupMemberPo(GroupMemberDto groupMemberDto);

    /**
     * ImGroupMemberPo -> GroupMemberDto
     */
    @Mappings({
            @Mapping(source = "userId", target = "targetUserId"),
            @Mapping(source = "nicknameIngroup", target = "alias"),
            @Mapping(source = "groupRole", target = "role", qualifiedByName = "schemaRoleToBusinessRole"),
            @Mapping(target = "userId", ignore = true),
            @Mapping(target = "mute", ignore = true),
            @Mapping(target = "muteDuration", ignore = true),
            @Mapping(target = "remark", ignore = true)
    })
    GroupMemberDto toGroupMemberDto(ImGroupMemberPo imGroupMemberPo);

    /**
     * List<ImGroupMemberPo> -> List<GroupMemberVo>
     */
    List<GroupMemberVo> toGroupMemberVoList(List<ImGroupMemberPo> imGroupMemberPos);

    @Named("schemaRoleToBusinessRole")
    default Integer schemaRoleToBusinessRole(Short schemaRole) {
        if (schemaRole == null) {
            return null;
        }
        return switch (schemaRole) {
            case 1 -> 0;
            case 2 -> 1;
            case 0 -> 2;
            default -> 2;
        };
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
}
