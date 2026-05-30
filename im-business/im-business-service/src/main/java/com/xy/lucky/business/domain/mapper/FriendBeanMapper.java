package com.xy.lucky.business.domain.mapper;

import com.xy.lucky.business.domain.dto.FriendDto;
import com.xy.lucky.business.domain.vo.FriendVo;
import com.xy.lucky.domain.po.ImFriendshipPo;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Mappings;
import org.mapstruct.Named;

import java.util.List;

/**
 * 好友相关实体映射
 */
@Mapper(componentModel = "spring")
public interface FriendBeanMapper {

    /**
     * ImFriendshipPo -> FriendVo
     */
    @Mappings({
            @Mapping(source = "userId", target = "userId"),
            @Mapping(source = "friendId", target = "friendId"),
            @Mapping(source = "relationStatus", target = "flag", qualifiedByName = "relationStatusToFlag"),
            @Mapping(source = "relationStatus", target = "black", qualifiedByName = "relationStatusToBlack"),
            @Mapping(source = "lastReadSequence", target = "sequence")
    })
    FriendVo toFriendVo(ImFriendshipPo imFriendshipPo);

    /**
     * FriendDto -> ImFriendshipPo
     */
    @Mappings({
            @Mapping(source = "fromId", target = "userId"),
            @Mapping(source = "toId", target = "friendId")
    })
    ImFriendshipPo toImFriendshipPo(FriendDto friendDto);

    /**
     * ImFriendshipPo -> FriendDto
     */
    @Mappings({
            @Mapping(source = "userId", target = "fromId"),
            @Mapping(source = "friendId", target = "toId")
    })
    FriendDto toFriendDto(ImFriendshipPo imFriendshipPo);

    /**
     * List<ImFriendshipPo> -> List<FriendVo>
     */
    List<FriendVo> toFriendVoList(List<ImFriendshipPo> imFriendshipPos);

    @Named("relationStatusToFlag")
    default Integer relationStatusToFlag(Short relationStatus) {
        return relationStatus != null && relationStatus == 1 ? 1 : 2;
    }

    @Named("relationStatusToBlack")
    default Integer relationStatusToBlack(Short relationStatus) {
        return relationStatus != null && relationStatus == 3 ? 2 : 1;
    }
}
