package com.xy.lucky.business.api.dto.relationship;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;

/**
 * 拉黑 / 解除拉黑请求。
 * <p>
 * 拉黑是单向的：只影响 fromId 自己的黑名单，toId 无感知。
 */
@Data
@Schema(description = "拉黑/解除拉黑请求")
public class FriendBlockDto implements Serializable {

    @NotNull(message = "用户ID不能为空")
    @Schema(description = "当前用户 ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long fromId;

    @NotNull(message = "目标用户ID不能为空")
    @Schema(description = "被拉黑/解除的用户 ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long toId;

    @Schema(description = "拉黑原因（可选）")
    private String reason;
}
