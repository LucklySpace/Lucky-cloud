package com.xy.lucky.business.domain.mapper;

import com.xy.lucky.business.api.dto.user.UserCreateDto;
import com.xy.lucky.business.api.dto.user.UserUpdateDto;
import com.xy.lucky.business.api.vo.user.UserProfileListVo;
import com.xy.lucky.business.api.vo.relationship.FriendProfileVo;
import com.xy.lucky.business.api.vo.user.UserProfileVo;
import com.xy.lucky.domain.po.ImUserDataPo;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Mappings;

import java.util.List;

/**
 * 用户资料 PO 与 API {@link UserProfileVo} 映射。
 */
@Mapper(componentModel = "spring", uses = MappingConverters.class)
public interface UserMapper {

    @Mappings({
            @Mapping(source = "nickname", target = "name"),
            @Mapping(source = "birthday", target = "birthday", qualifiedByName = "localDateToString"),
            @Mapping(source = "gender", target = "gender", qualifiedByName = "shortToInteger")
    })
    UserProfileVo toUserProfileVo(ImUserDataPo po);

    @Mappings({
            @Mapping(source = "nickname", target = "name"),
            @Mapping(source = "userId", target = "friendId"),
            @Mapping(source = "birthday", target = "birthday", qualifiedByName = "localDateToString"),
            @Mapping(source = "gender", target = "gender", qualifiedByName = "shortToInteger")
    })
    FriendProfileVo toFriendProfileVo(ImUserDataPo po);

    @Mappings({
            @Mapping(source = "name", target = "nickname"),
            @Mapping(source = "birthday", target = "birthday", qualifiedByName = "stringToLocalDate")
    })
    ImUserDataPo toImUserDataPo(UserCreateDto dto);

    @Mappings({
            @Mapping(source = "name", target = "nickname"),
            @Mapping(source = "birthday", target = "birthday", qualifiedByName = "stringToLocalDate")
    })
    ImUserDataPo toImUserDataPo(UserUpdateDto dto);

    List<UserProfileVo> toUserProfileVoList(List<UserProfileVo> list);

    default UserProfileListVo toListVo(List<UserProfileVo> list) {
        return new UserProfileListVo(list == null ? List.of() : list);
    }
}
