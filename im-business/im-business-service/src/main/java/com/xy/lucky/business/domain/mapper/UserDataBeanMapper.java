package com.xy.lucky.business.domain.mapper;

import com.xy.lucky.business.domain.dto.UserDto;
import com.xy.lucky.business.domain.vo.FriendVo;
import com.xy.lucky.business.domain.vo.UserVo;
import com.xy.lucky.domain.po.ImUserDataPo;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Mappings;
import org.mapstruct.Named;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;

/**
 * 用户数据相关实体映射
 */
@Mapper(componentModel = "spring")
public interface UserDataBeanMapper {

    /**
     * ImUserDataPo -> UserVo
     */
    @Mappings({
            @Mapping(source = "nickname", target = "name"),
            @Mapping(source = "birthday", target = "birthday", qualifiedByName = "localDateToString")
    })
    UserVo toUserVo(ImUserDataPo imUserDataPo);

    /**
     * UserVo -> ImUserDataPo
     */
    @Mappings({
            @Mapping(source = "name", target = "nickname"),
            @Mapping(source = "birthday", target = "birthday", qualifiedByName = "stringToLocalDate")
    })
    ImUserDataPo toImUserDataPo(UserVo userVo);

    /**
     * UserDto -> ImUserDataPo
     */
    @Mappings({
            @Mapping(source = "name", target = "nickname"),
            @Mapping(source = "birthday", target = "birthday", qualifiedByName = "stringToLocalDate")
    })
    ImUserDataPo toImUserDataPo(UserDto userDto);

    /**
     * ImUserDataPo -> UserDto
     */
    @Mappings({
            @Mapping(source = "nickname", target = "name"),
            @Mapping(source = "birthday", target = "birthday", qualifiedByName = "localDateToString")
    })
    UserDto toUserDto(ImUserDataPo imUserDataPo);

    /**
     * UserDto -> UserVo
     */
    UserVo toUserVo(UserDto userDto);

    /**
     * UserVo -> UserDto
     */
    UserDto toUserDto(UserVo userVo);

    /**
     * ImUserDataPo -> FriendVo
     */
    @Mappings({
            @Mapping(source = "nickname", target = "name"),
            @Mapping(source = "birthday", target = "birthDay", qualifiedByName = "localDateToString")
    })
    FriendVo toFriendVo(ImUserDataPo imUserDataPo);

    /**
     * List<ImUserDataPo> -> List<UserVo>
     */
    List<UserVo> toUserVoList(List<ImUserDataPo> imUserDataPos);

    @Named("localDateToString")
    default String localDateToString(LocalDate value) {
        return value == null ? null : value.toString();
    }

    @Named("stringToLocalDate")
    default LocalDate stringToLocalDate(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeParseException ex) {
            return null;
        }
    }
}
