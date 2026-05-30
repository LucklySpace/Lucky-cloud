package com.xy.lucky.auth.api.vo;


import com.fasterxml.jackson.annotation.JsonInclude;
import com.xy.lucky.core.constants.IMConstant;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

import java.io.Serial;
import java.io.Serializable;
import java.util.Collections;
import java.util.List;

/**
 * 登录成功响应
 *
 * <p>包含双令牌（accessToken / refreshToken）、令牌版本号，以及客户端建立 WebSocket
 * 长连接所需的 im-connect 节点地址列表（{@code connectEndpoints}）。
 * 字段值为 null 时不参与 JSON 序列化（{@code @JsonInclude(NON_NULL)}）。
 */
@Data
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
@Accessors(chain = true)
@AllArgsConstructor
@NoArgsConstructor
@Schema(description = "用户登录成功响应")
public class LoginVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "accessToken")
    private String accessToken;

    @Schema(description = "refreshToken")
    private String refreshToken;

    @Schema(description = "userId")
    private String userId;

    @Schema(description = "token 类型", example = "Bearer")
    private String tokenType = IMConstant.BEARER_PREFIX;

    @Schema(description = "accessToken  过期时间(单位：秒)", example = "604800")
    private Long accessExpiration;

    @Schema(description = "refreshToken 过期时间(单位：秒)", example = "604800")
    private Long refreshExpiration;

    @Schema(description = "token版本")
    private String version;

    @Schema(description = "im-connect endpoints")
    private List<ConnectEndpointVo> connectEndpoints = Collections.emptyList();

}