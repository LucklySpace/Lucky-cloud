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

    /**
     * 库里的 {@link LocalDateTime} 一律装 **UTC** 值，故转回 epoch 必须按 {@link ZoneOffset#UTC}。
     *
     * <p>写入侧是 {@code MessageMapper.epochMilliToLocalDateTime}，用的就是
     * {@code ZoneOffset.UTC}——读写口径必须成对，否则偏差就是服务器时区的偏移量。</p>
     *
     * <p><b>不要再加一个「按系统时区」的版本</b>：曾经有过 {@code localDateTimeToEpochMilliSystem}
     * （{@code ZoneId.systemDefault()}），被 {@code ChatMapper.messageTime} 用着。它只在
     * 「服务器恰好跑在 UTC」时碰巧正确——本仓库没有任何地方固定 JVM 时区，所以那是把正确性
     * 押在部署环境上：一旦容器时区是 UTC+8，会话列表时间就偏 -8 小时。</p>
     */
    @Named("localDateTimeToEpochMilli")
    public Long localDateTimeToEpochMilli(LocalDateTime value) {
        return value == null ? null : value.atZone(ZoneOffset.UTC).toInstant().toEpochMilli();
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
