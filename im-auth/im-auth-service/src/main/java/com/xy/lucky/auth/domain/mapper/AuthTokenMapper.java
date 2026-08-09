package com.xy.lucky.auth.domain.mapper;

import com.xy.lucky.auth.api.vo.AuthRefreshTokenVo;
import com.xy.lucky.auth.api.vo.LoginVo;
import com.xy.lucky.auth.api.vo.oauth.OAuth2TokenVo;
import com.xy.lucky.auth.domain.dto.AuthTokenPair;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Mappings;

import java.util.List;

/**
 * 认证令牌对与 API 响应映射。
 */
@Mapper(componentModel = "spring", uses = AuthMappingConverters.class)
public interface AuthTokenMapper {

    @Mappings({
            @Mapping(target = "userId", source = "userId"),
            @Mapping(target = "accessToken", source = "pair.accessToken"),
            @Mapping(target = "refreshToken", source = "pair.refreshToken"),
            @Mapping(target = "accessExpiration", source = "pair.accessExpiresIn"),
            @Mapping(target = "refreshExpiration", source = "pair.refreshExpiresIn"),
            @Mapping(target = "tokenType", ignore = true),
            @Mapping(target = "version", ignore = true),
            @Mapping(target = "region", ignore = true),
            @Mapping(target = "wsEndpoint", ignore = true),
            @Mapping(target = "wsFallbackEndpoints", ignore = true),
            // 二次验证挑战字段仅在登录安全链路手工设置，签发令牌时恒为空
            @Mapping(target = "needVerify", ignore = true),
            @Mapping(target = "verifyTicket", ignore = true),
            @Mapping(target = "verifyReason", ignore = true),
            @Mapping(target = "maskedMobile", ignore = true)
    })
    LoginVo toLoginVo(Long userId, AuthTokenPair pair);

    @Mappings({
            @Mapping(target = "userId", source = "userId", qualifiedByName = "stringToLong"),
            @Mapping(target = "accessToken", source = "accessToken"),
            @Mapping(target = "refreshToken", source = "refreshToken"),
            @Mapping(target = "accessExpiration", source = "accessExpiresIn"),
            @Mapping(target = "refreshExpiration", source = "refreshExpiresIn")
    })
    AuthRefreshTokenVo toRefreshVo(AuthTokenPair pair);

    @Mappings({
            @Mapping(target = "accessToken", source = "pair.accessToken"),
            @Mapping(target = "refreshToken", source = "pair.refreshToken"),
            @Mapping(target = "expiresIn", source = "pair.accessExpiresIn", qualifiedByName = "longExpiresIn"),
            @Mapping(target = "scope", source = "scope"),
            @Mapping(target = "tokenType", ignore = true)
    })
    OAuth2TokenVo toOAuth2TokenVo(AuthTokenPair pair, List<String> scope);
}
