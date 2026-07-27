package com.xy.lucky.lbs.converter;

import com.xy.lucky.lbs.domain.dto.LocationUpdateDto;
import com.xy.lucky.lbs.domain.po.LocationHistoryPo;
import com.xy.lucky.lbs.domain.vo.LocationVo;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface LocationConverter {

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createTime", ignore = true)
    @Mapping(target = "geohash", ignore = true)
    // userId 由鉴权上下文注入、非取自 DTO；distance 为查询期瞬态展示字段，均不从 DTO 映射
    @Mapping(target = "userId", ignore = true)
    @Mapping(target = "distance", ignore = true)
    LocationHistoryPo toPo(LocationUpdateDto dto);

    @Mapping(target = "distance", ignore = true)
    LocationVo toVo(LocationHistoryPo entity);
}
