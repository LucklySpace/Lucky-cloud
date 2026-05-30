package com.xy.lucky.business.api.dto.user;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;

/**
 * 查询单个用户资料请求（GET 查询参数绑定）。
 */
@Data
@Schema(description = "用户详情查询请求")
public class UserOneDto implements Serializable {

    @NotNull(message = "用户ID不能为空")
    @Schema(description = "用户 ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long userId;
}
