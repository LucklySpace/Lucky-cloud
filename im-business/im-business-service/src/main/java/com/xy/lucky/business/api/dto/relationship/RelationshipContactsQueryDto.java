package com.xy.lucky.business.api.dto.relationship;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;

/**
 * 好友列表查询（GET 参数绑定）。
 */
@Data
@Schema(description = "好友列表查询参数")
public class RelationshipContactsQueryDto implements Serializable {

    @NotNull(message = "用户ID不能为空")
    @Schema(description = "当前用户 ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long userId;

    @Schema(description = "关系增量序列（可选）")
    private Long sequence;
}
