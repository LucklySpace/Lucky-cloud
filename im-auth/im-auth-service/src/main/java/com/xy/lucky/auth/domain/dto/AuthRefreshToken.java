package com.xy.lucky.auth.domain.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

import java.io.Serial;
import java.io.Serializable;

/**
 * RefreshToken 元数据
 *
 * <p>存储于 Redis，用于校验 refreshToken 的合法性与有效性。
 * {@code tokenVersion} 与用户全局版本号比对，实现踢人和全局会话失效：
 * 若 Redis 中用户版本已递增，则该 refreshToken 即刻作废。
 */
@Data
@Builder
@Accessors(chain = true)
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "刷新令牌元数据")
public class AuthRefreshToken implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "用户 ID")
    private String userId;

    @Schema(description = "设备唯一标识")
    private String deviceId;

    @Schema(description = "签发时间戳")
    private long issuedAt;

    @Schema(description = "令牌版本号，用于踢人和会话失效控制")
    private long tokenVersion;
}
