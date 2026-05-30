package com.xy.lucky.auth.api.dto.oauth;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.BindParam;

import java.io.Serializable;

/**
 * OAuth2.1 令牌端点（/token）表单参数绑定对象。
 *
 * <p>适用于 {@code application/x-www-form-urlencoded} 提交；PKCE {@code code_verifier}
 * 在客户端未启用 PKCE 时可为空（由服务端按客户端配置再校验）。
 */
@Schema(description = "OAuth2 令牌交换请求参数")
public record OAuth2TokenDto(
        @NotBlank(message = "grant_type 不能为空")
        @BindParam("grant_type")
        @Schema(description = "授权类型，固定为 authorization_code", requiredMode = Schema.RequiredMode.REQUIRED)
        String grantType,

        @NotBlank(message = "code 不能为空")
        @BindParam("code")
        @Schema(description = "授权码", requiredMode = Schema.RequiredMode.REQUIRED)
        String code,

        @NotBlank(message = "redirect_uri 不能为空")
        @BindParam("redirect_uri")
        @Schema(description = "回调地址，须与授权步骤一致", requiredMode = Schema.RequiredMode.REQUIRED)
        String redirectUri,

        @BindParam("code_verifier")
        @Schema(description = "PKCE code_verifier 原文")
        String codeVerifier,

        @NotBlank(message = "client_id 不能为空")
        @BindParam("client_id")
        @Schema(description = "客户端标识", requiredMode = Schema.RequiredMode.REQUIRED)
        String clientId
) implements Serializable {
}
