package com.xy.lucky.auth.domain.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

import java.io.Serial;
import java.io.Serializable;

/**
 * 认证令牌对
 *
 * <p>登录成功后由 {@code AuthTokenService} 签发，包含 accessToken、refreshToken
 * 及各自的有效期（秒），供上层服务封装成最终的登录响应返回给客户端。
 */
@Data
@Accessors(chain = true)
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "认证令牌对")
public class AuthTokenPair implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "用户ID")
    private String userId;

    @Schema(description = "访问令牌")
    private String accessToken;

    @Schema(description = "刷新令牌")
    private String refreshToken;

    @Schema(description = "访问令牌有效期(秒)")
    private Long accessExpiresIn;

    @Schema(description = "刷新令牌有效期(秒)")
    private Long refreshExpiresIn;
}

