package com.xy.lucky.business.api.dto.relationship;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;

/**
 * 仅含用户 ID 的关系链查询（群列表、好友请求列表等）。
 */
@Data
@Schema(description = "用户维度查询参数")
public class RelationshipUserIdQueryDto implements Serializable {

    @NotNull(message = "用户ID不能为空")
    @Schema(description = "当前用户 ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long userId;
}
