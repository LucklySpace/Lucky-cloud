package com.xy.lucky.auth.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.io.Serializable;

/**
 * 按用户 ID 查询的认证侧 GET 请求（用户信息、在线状态等）。
 */
@Data
@Schema(description = "用户 ID 查询参数")
public class AuthUserIdQueryDto implements Serializable {

    @NotBlank(message = "userId 不能为空")
    @Schema(description = "用户 ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private String userId;
}
