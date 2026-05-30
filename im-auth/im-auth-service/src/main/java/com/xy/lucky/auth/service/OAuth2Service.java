package com.xy.lucky.auth.service;

import com.xy.lucky.auth.api.dto.oauth.OAuth2AuthorizeDto;
import com.xy.lucky.auth.api.vo.oauth.OAuth2AuthorizeVo;
import com.xy.lucky.auth.api.dto.oauth.OAuth2TokenDto;
import com.xy.lucky.auth.api.vo.oauth.OAuth2TokenVo;
import jakarta.servlet.http.HttpServletRequest;

/**
 * OAuth2.1 规范核心服务接口，支持 PKCE 扩展
 */
public interface OAuth2Service {

    /**
     * 处理 OAuth2 授权请求，生成授权码。
     *
     * @param request           当前请求上下文
     * @param authorizeRequest  授权参数（查询串绑定）
     * @return 授权结果
     */
    OAuth2AuthorizeVo authorize(HttpServletRequest request, OAuth2AuthorizeDto authorizeRequest);

    /**
     * 使用授权码和 PKCE 校验码换取令牌
     *
     * @param request      当前请求上下文
     * @param tokenRequest 令牌请求参数（表单绑定）
     * @return 令牌结果
     */
    OAuth2TokenVo token(HttpServletRequest request, OAuth2TokenDto tokenRequest);
}

