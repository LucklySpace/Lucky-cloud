package com.xy.lucky.auth.api.dto.oauth;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.BindParam;

import java.io.Serializable;

/**
 * OAuth2.1 授权端点（/authorize）查询参数绑定对象。
 *
 * <p>使用 {@link BindParam} 将 OAuth2 规范中的 snake_case 查询参数绑定到 Java 字段；
 * PKCE 相关字段在部分客户端配置下可为空，具体强制策略见
 * {@link com.xy.lucky.auth.service.impl.OAuth2ServiceImpl}。
 */
@Schema(description = "OAuth2 授权请求参数")
public record OAuth2AuthorizeDto(
        @NotBlank(message = "response_type 不能为空")
        @BindParam("response_type")
        @Schema(description = "响应类型，固定为 code", requiredMode = Schema.RequiredMode.REQUIRED)
        String responseType,

        @NotBlank(message = "client_id 不能为空")
        @BindParam("client_id")
        @Schema(description = "客户端标识", requiredMode = Schema.RequiredMode.REQUIRED)
        String clientId,

        @NotBlank(message = "redirect_uri 不能为空")
        @BindParam("redirect_uri")
        @Schema(description = "回调地址", requiredMode = Schema.RequiredMode.REQUIRED)
        String redirectUri,

        @BindParam("code_challenge")
        @Schema(description = "PKCE code_challenge（Base64URL(SHA256(verifier))）")
        String codeChallenge,

        @BindParam("code_challenge_method")
        @Schema(description = "PKCE 挑战方法，推荐 S256")
        String codeChallengeMethod,

        @BindParam("state")
        @Schema(description = "防 CSRF 的 state，原样回传")
        String state,

        @BindParam("scope")
        @Schema(description = "授权范围，空格或逗号分隔")
        String scope
) implements Serializable {
}
