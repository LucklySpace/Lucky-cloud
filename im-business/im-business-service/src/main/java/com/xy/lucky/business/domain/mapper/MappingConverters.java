package com.xy.lucky.business.domain.mapper;

import org.mapstruct.Named;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;

/**
 * 跨层复用的 MapStruct 类型转换器。
 */
@Component
public class MappingConverters {

    @Named("longToString")
    public String longToString(Long value) {
        return value == null ? null : String.valueOf(value);
    }

    @Named("shortToInteger")
    public Integer shortToInteger(Short value) {
        return value == null ? null : value.intValue();
    }

    @Named("localDateToString")
    public String localDateToString(LocalDate value) {
        return value == null ? null : value.toString();
    }

    @Named("stringToLocalDate")
    public LocalDate stringToLocalDate(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeParseException ex) {
            return null;
        }
    }

    @Named("localDateTimeToEpochMilli")
    public Long localDateTimeToEpochMilli(LocalDateTime value) {
        return value == null ? null : value.atZone(ZoneOffset.UTC).toInstant().toEpochMilli();
    }

    @Named("localDateTimeToEpochMilliSystem")
    public Long localDateTimeToEpochMilliSystem(LocalDateTime value) {
        if (value == null) {
            return null;
        }
        return value.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
    }

    @Named("longToUnreadInt")
    public Integer longToUnreadInt(Long value) {
        if (value == null) {
            return 0;
        }
        return value > Integer.MAX_VALUE ? Integer.MAX_VALUE : value.intValue();
    }

    @Named("schemaRoleToBusinessRole")
    public Integer schemaRoleToBusinessRole(Short schemaRole) {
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
}
