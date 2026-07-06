package com.xy.lucky.auth.domain.mapper;

import com.xy.lucky.auth.api.vo.QRCodeVo;
import com.xy.lucky.auth.domain.model.QRCode;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Mappings;

import java.util.Map;

/**
 * 二维码状态模型与 API VO 映射。
 */
@Mapper(componentModel = "spring")
public interface QRCodeMapper {

    @Mappings({
            @Mapping(target = "message", ignore = true),
            @Mapping(target = "imageBase64", ignore = true),
            @Mapping(target = "expireAt", ignore = true),
            @Mapping(target = "extra", ignore = true)
    })
    QRCodeVo toVo(QRCode qr);

    @Mappings({
            @Mapping(target = "code", source = "code"),
            @Mapping(target = "status", source = "status"),
            @Mapping(target = "imageBase64", source = "imageBase64"),
            @Mapping(target = "expireAt", source = "expireAt"),
            @Mapping(target = "message", ignore = true),
            @Mapping(target = "extra", ignore = true)
    })
    QRCodeVo toGeneratedVo(String code, String status, String imageBase64, long expireAt);

    @Mappings({
            @Mapping(target = "code", source = "code"),
            @Mapping(target = "status", source = "status"),
            @Mapping(target = "message", ignore = true),
            @Mapping(target = "imageBase64", ignore = true),
            @Mapping(target = "expireAt", ignore = true),
            @Mapping(target = "extra", ignore = true)
    })
    QRCodeVo toStatusVo(String code, String status);

    @Mappings({
            @Mapping(target = "code", source = "code"),
            @Mapping(target = "status", source = "status"),
            @Mapping(target = "expireAt", source = "expireAt"),
            @Mapping(target = "message", ignore = true),
            @Mapping(target = "imageBase64", ignore = true),
            @Mapping(target = "extra", ignore = true)
    })
    QRCodeVo toAuthorizedScanVo(String code, String status, long expireAt);

    @Mappings({
            @Mapping(target = "code", source = "code"),
            @Mapping(target = "status", source = "status"),
            @Mapping(target = "expireAt", source = "expireAt"),
            @Mapping(target = "extra", source = "extra"),
            @Mapping(target = "message", ignore = true),
            @Mapping(target = "imageBase64", ignore = true)
    })
    QRCodeVo toAuthorizedStatusVo(String code, String status, long expireAt, Map<String, Object> extra);
}
