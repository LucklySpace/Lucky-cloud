package com.xy.lucky.auth.api.vo.oauth;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

import java.io.Serial;
import java.io.Serializable;

/**
 * OAuth2 授权端点响应
 *
 * <p>授权码流程第一步的响应，返回短暂有效的授权码及重定向地址。
 * 客户端收到后应立即携带 {@code code} 和 {@code code_verifier} 请求 token 端点换取正式令牌。
 */
@Data
@Accessors(chain = true)
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "OAuth2 授权码响应")
public class OAuth2AuthorizeVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "授权码")
    private String code;

    @Schema(description = "透传的 state")
    private String state;

    @Schema(description = "重定向地址")
    private String redirectUri;

    @Schema(description = "过期时间(秒)")
    private long expiresIn;
}

