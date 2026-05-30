package com.xy.lucky.business.domain.mapper;

import com.xy.lucky.business.domain.dto.GroupDto;
import com.xy.lucky.business.domain.vo.GroupVo;
import com.xy.lucky.domain.po.ImGroupPo;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Mappings;

import java.util.List;

/**
 * 群组相关实体映射
 */
@Mapper(componentModel = "spring")
public interface GroupBeanMapper {

    /**
     * ImGroupPo -> GroupVo
     */
    @Mappings({
            @Mapping(source = "ownerId", target = "ownerId"),
            @Mapping(source = "groupAvatar", target = "avatar"),
            @Mapping(source = "groupRemark", target = "introduction"),
            @Mapping(source = "groupStatus", target = "status")
    })
    GroupVo toGroupVo(ImGroupPo imGroupPo);

    /**
     * GroupDto -> ImGroupPo
     */
    @Mappings({
            @Mapping(source = "userId", target = "ownerId"),
            @Mapping(source = "avatar", target = "groupAvatar"),
            @Mapping(source = "introduction", target = "groupRemark"),
            @Mapping(source = "status", target = "groupStatus")
    })
    ImGroupPo toImGroupPo(GroupDto groupDto);

    /**
     * ImGroupPo -> GroupDto
     */
    @Mappings({
            @Mapping(source = "groupAvatar", target = "avatar"),
            @Mapping(source = "groupRemark", target = "introduction"),
            @Mapping(source = "groupStatus", target = "status")
    })
    GroupDto toGroupDto(ImGroupPo imGroupPo);

    /**
     * List<ImGroupPo> -> List<GroupVo>
     */
    List<GroupVo> toGroupVoList(List<ImGroupPo> imGroupPos);
}
