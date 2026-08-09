package com.xy.lucky.auth.domain.mapper;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xy.lucky.core.constants.NacosMetadataConstants;
import org.mapstruct.Named;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * 认证模块 MapStruct 类型转换器。
 */
@Component
public class AuthMappingConverters {

    private final ObjectMapper objectMapper;

    public AuthMappingConverters(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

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
        if (!StringUtils.hasText(value)) {
            return null;
        }
        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeParseException ex) {
            return null;
        }
    }

    @Named("stringToLong")
    public Long stringToLong(String value) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    @Named("longExpiresIn")
    public long longExpiresIn(Long value) {
        return value == null ? 0L : value;
    }

    @Named("metadataRegion")
    public String metadataRegion(Map<String, String> metadata) {
        return metadata == null ? null : metadata.get(NacosMetadataConstants.REGION);
    }

    @Named("metadataWsPath")
    public String metadataWsPath(Map<String, String> metadata) {
        return metadata == null ? null : metadata.get(NacosMetadataConstants.WS_PATH);
    }

    @Named("metadataPublicWsEndpoint")
    public String metadataPublicWsEndpoint(Map<String, String> metadata) {
        return metadata == null ? null : metadata.get(NacosMetadataConstants.PUBLIC_WS_ENDPOINT);
    }

    @Named("metadataPriority")
    public Integer metadataPriority(Map<String, String> metadata) {
        if (metadata == null) {
            return 0;
        }
        try {
            return Integer.parseInt(metadata.get(NacosMetadataConstants.PRIORITY));
        } catch (Exception ex) {
            return 0;
        }
    }

    @Named("metadataProtocols")
    public List<String> metadataProtocols(Map<String, String> metadata) {
        if (metadata == null) {
            return Collections.emptyList();
        }
        try {
            List<String> parsed = objectMapper.readValue(metadata.get(NacosMetadataConstants.PROTOCOLS), new TypeReference<>() {});
            return parsed == null ? Collections.emptyList() : parsed;
        } catch (Exception ex) {
            return Collections.emptyList();
        }
    }
}
