package com.xy.lucky.auth.controller;

import com.xy.lucky.auth.api.dto.oauth.OAuth2AuthorizeDto;
import com.xy.lucky.auth.api.vo.oauth.OAuth2AuthorizeVo;
import com.xy.lucky.auth.api.dto.oauth.OAuth2TokenDto;
import com.xy.lucky.auth.api.vo.oauth.OAuth2TokenVo;
import com.xy.lucky.auth.service.OAuth2Service;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * OAuth2.1 授权码流程接口
 *
 * <p>实现基于 PKCE 的 OAuth2.1 授权码流程，完整交互步骤：
 * <ol>
 *   <li>客户端本地生成随机 {@code code_verifier}，计算 {@code code_challenge = BASE64URL(SHA-256(code_verifier))}</li>
 *   <li>客户端携带 {@code code_challenge} 调用 {@link #authorize} 获取授权码</li>
 *   <li>客户端携带 {@code code_verifier} 调用 {@link #token} 换取正式令牌，服务端验证 PKCE 一致性</li>
 * </ol>
 *
 * <p>所有接口在网关层已做登录拦截，只有已认证用户才能发起授权请求。
 *
 * <p>参数通过 {@link OAuth2AuthorizeDto} / {@link OAuth2TokenDto} 绑定，
 * 便于统一校验与 OpenAPI 文档化；授权端点使用 GET 查询参数，令牌端点使用表单（{@code application/x-www-form-urlencoded}）。
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping({"/api/oauth2", "/api/{version}/oauth2"})
@Tag(name = "OAuth2", description = "OAuth2.1 认证中心")
public class OAuth2Controller {

    private final OAuth2Service oauth2Service;

    @GetMapping("/authorize")
    @Operation(summary = "授权码请求", description = "遵循 OAuth2.1 规范，支持 PKCE 挑战。成功后将重定向至指定 URI 并携带 code。")
    public OAuth2AuthorizeVo authorize(HttpServletRequest request,
                                           @Valid @ModelAttribute OAuth2AuthorizeDto authorizeRequest) {
        log.info("OAuth2 授权码请求: event=auth.oauth action=authorize status=received clientId={} responseType={}",
                authorizeRequest.clientId(), authorizeRequest.responseType());
        return oauth2Service.authorize(request, authorizeRequest);
    }

    @PostMapping("/token")
    @Operation(summary = "换取访问令牌", description = "使用授权码及 PKCE 校验码换取正式的 AccessToken 和 RefreshToken。")
    public OAuth2TokenVo token(HttpServletRequest request,
                                   @Valid @ModelAttribute OAuth2TokenDto tokenRequest) {
        // 不打印授权码 code 与 PKCE code_verifier
        log.info("OAuth2 令牌交换请求: event=auth.oauth action=token status=received grantType={} clientId={}",
                tokenRequest.grantType(), tokenRequest.clientId());
        return oauth2Service.token(request, tokenRequest);
    }
}
