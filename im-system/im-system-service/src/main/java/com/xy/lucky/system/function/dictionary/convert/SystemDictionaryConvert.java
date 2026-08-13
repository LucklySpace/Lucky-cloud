package com.xy.lucky.system.function.dictionary.convert;

import com.xy.lucky.system.function.dictionary.domain.SysDictItemPo;
import com.xy.lucky.system.function.dictionary.domain.SysDictTypePo;
import com.xy.lucky.system.function.dictionary.dto.DictionaryVo;
import org.mapstruct.Mapper;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface SystemDictionaryConvert {

    DictionaryVo.Type toVo(SysDictTypePo source);

    DictionaryVo.Item toVo(SysDictItemPo source);
}
