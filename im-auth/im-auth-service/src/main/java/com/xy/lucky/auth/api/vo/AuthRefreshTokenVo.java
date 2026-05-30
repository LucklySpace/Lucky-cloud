package com.xy.lucky.auth.api.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

import java.io.Serial;
import java.io.Serializable;

/**
 * 刷新令牌接口响应
 *
 * <p>客户端凭有效 refreshToken 换取新令牌对时，服务端返回此对象。
 */
@Data
@Accessors(chain = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "刷新令牌元数据响应")
public class AuthRefreshTokenVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "用户 ID")
    private String userId;

    @Schema(description = "访问令牌")
    private String accessToken;

    @Schema(description = "刷新令牌")
    private String refreshToken;

    @Schema(description = "访问令牌过期时间（秒）")
    private Long accessExpiration;

    @Schema(description = "刷新令牌过期时间（秒）")
    private Long refreshExpiration;

}
