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
import java.util.List;
import java.util.Map;

/**
 * 登录成功响应
 *
 * <p>包含双令牌（accessToken / refreshToken）、令牌版本号，以及客户端建立 WebSocket
 * 长连接路由（{@code region}/{@code wsEndpoint}/{@code wsFallbackEndpoints}）。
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
    private Long userId;

    @Schema(description = "token 类型", example = "Bearer")
    private String tokenType = IMConstant.BEARER_PREFIX;

    @Schema(description = "accessToken  过期时间(单位：秒)", example = "604800")
    private Long accessExpiration;

    @Schema(description = "refreshToken 过期时间(单位：秒)", example = "604800")
    private Long refreshExpiration;

    @Schema(description = "token版本")
    private String version;

    @Schema(description = "服务端选定的连接区域", example = "ap-sg")
    private String region;

    @Schema(description = "首选 WebSocket 完整地址", example = "wss://ws-sg-01.luckyweb.net/im")
    private String wsEndpoint;

    @Schema(description = "按优先级排序的 WebSocket 备用完整地址")
    @Builder.Default
    private List<String> wsFallbackEndpoints = List.of();

    @Schema(description = "客户端可见配置（im_config 中 scope∈{CLIENT,BOTH} 的键值，非敏感；平台专用配置绝不出现于此）")
    @Builder.Default
    private Map<String, String> clientConfig = Map.of();

    // ==================== 二次验证挑战（异地 / 换设备登录） ====================
    // 触发时本响应不含令牌：needVerify=true，客户端凭 verifyTicket 走
    // POST /login/verify/sms（发码）→ POST /login/verify（校验并签发令牌）。

    @Schema(description = "是否需要二次验证（异地/新设备）；为 true 时本响应不含令牌")
    private Boolean needVerify;

    @Schema(description = "二次验证票据（短 TTL，一次性）")
    private String verifyTicket;

    @Schema(description = "触发原因", example = "NEW_DEVICE | NEW_REGION")
    private String verifyReason;

    @Schema(description = "验证码接收手机号掩码（如 138****8000）")
    private String maskedMobile;

}
