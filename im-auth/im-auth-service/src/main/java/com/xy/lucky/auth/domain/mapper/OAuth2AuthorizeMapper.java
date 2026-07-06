package com.xy.lucky.auth.domain.mapper;

import com.xy.lucky.auth.api.vo.oauth.OAuth2AuthorizeVo;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/**
 * OAuth2 授权响应映射。
 */
@Mapper(componentModel = "spring")
public interface OAuth2AuthorizeMapper {

    @Mapping(target = "code", source = "code")
    @Mapping(target = "state", source = "state")
    @Mapping(target = "redirectUri", source = "redirectUri")
    @Mapping(target = "expiresIn", source = "expiresIn")
    OAuth2AuthorizeVo toAuthorizeVo(String code, String state, String redirectUri, long expiresIn);
}
