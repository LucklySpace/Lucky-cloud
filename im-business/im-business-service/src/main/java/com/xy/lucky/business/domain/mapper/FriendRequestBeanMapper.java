package com.xy.lucky.business.domain.mapper;

import com.xy.lucky.business.domain.dto.FriendRequestDto;
import com.xy.lucky.business.domain.vo.FriendshipRequestVo;
import com.xy.lucky.domain.po.ImFriendshipRequestPo;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Mappings;
import org.mapstruct.Named;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

/**
 * 好友请求相关实体映射
 */
@Mapper(componentModel = "spring")
public interface FriendRequestBeanMapper {

    /**
     * ImFriendshipRequestPo -> FriendshipRequestVo
     */
    @Mappings({
            @Mapping(source = "applyId", target = "id"),
            @Mapping(source = "userId", target = "fromId"),
            @Mapping(source = "targetId", target = "toId"),
            @Mapping(source = "applyReason", target = "message"),
            @Mapping(source = "createTime", target = "createTime", qualifiedByName = "localDateTimeToEpochMilli"),
            @Mapping(source = "status", target = "approveStatus")
    })
    FriendshipRequestVo toFriendshipRequestVo(ImFriendshipRequestPo imFriendshipRequestPo);

    /**
     * FriendRequestDto -> ImFriendshipRequestPo
     */
    @Mappings({
            @Mapping(source = "id", target = "applyId"),
            @Mapping(source = "fromId", target = "userId"),
            @Mapping(source = "toId", target = "targetId"),
            @Mapping(source = "message", target = "applyReason"),
            @Mapping(source = "approveStatus", target = "status")
    })
    ImFriendshipRequestPo toImFriendshipRequestPo(FriendRequestDto friendRequestDto);

    /**
     * ImFriendshipRequestPo -> FriendRequestDto
     */
    @Mappings({
            @Mapping(source = "applyId", target = "id"),
            @Mapping(source = "userId", target = "fromId"),
            @Mapping(source = "targetId", target = "toId"),
            @Mapping(source = "applyReason", target = "message"),
            @Mapping(source = "status", target = "approveStatus")
    })
    FriendRequestDto toFriendRequestDto(ImFriendshipRequestPo imFriendshipRequestPo);

    /**
     * List<ImFriendshipRequestPo> -> List<FriendshipRequestVo>
     */
    List<FriendshipRequestVo> toFriendshipRequestVoList(List<ImFriendshipRequestPo> imFriendshipRequestPos);

    @Named("localDateTimeToEpochMilli")
    default Long localDateTimeToEpochMilli(LocalDateTime value) {
        return value == null ? null : value.toInstant(ZoneOffset.UTC).toEpochMilli();
    }
}
