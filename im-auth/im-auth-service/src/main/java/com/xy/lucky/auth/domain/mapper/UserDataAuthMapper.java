package com.xy.lucky.auth.domain.mapper;

import com.xy.lucky.auth.api.vo.UserVo;
import com.xy.lucky.domain.po.ImUserDataPo;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Mappings;

/**
 * 用户资料 PO 与 API VO 映射。
 */
@Mapper(componentModel = "spring", uses = AuthMappingConverters.class)
public interface UserDataAuthMapper {

    @Mappings({
            @Mapping(target = "userId", source = "userId"),
            @Mapping(target = "name", source = "nickname"),
            @Mapping(target = "gender", source = "gender", qualifiedByName = "shortToInteger"),
            @Mapping(target = "birthday", source = "birthday", qualifiedByName = "localDateToString")
    })
    UserVo toUserVo(ImUserDataPo po);
}
