package com.xy.lucky.business.api.dto.relationship;

import com.xy.lucky.business.domain.dto.validation.ValidationGroups;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;

/**
 * 查询指定用户资料及与当前用户的关系标记。
 */
@Data
@Schema(description = "好友资料查询请求")
public class FriendDetailQueryDto implements Serializable {

    @NotNull(message = "用户ID不能为空", groups = ValidationGroups.Query.class)
    @Schema(description = "当前用户 ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long fromId;

    @NotNull(message = "好友ID不能为空", groups = ValidationGroups.Query.class)
    @Schema(description = "目标用户 ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long toId;
}
