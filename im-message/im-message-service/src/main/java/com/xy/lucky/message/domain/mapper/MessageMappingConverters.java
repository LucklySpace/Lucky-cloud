package com.xy.lucky.message.domain.mapper;

import org.mapstruct.Named;
import org.springframework.stereotype.Component;

/**
 * 消息模块 MapStruct 类型转换器。
 */
@Component
public class MessageMappingConverters {

    @Named("shortToInteger")
    public Integer shortToInteger(Short value) {
        return value == null ? null : value.intValue();
    }

    @Named("longToString")
    public String longToString(Long value) {
        return value == null ? null : String.valueOf(value);
    }
}
