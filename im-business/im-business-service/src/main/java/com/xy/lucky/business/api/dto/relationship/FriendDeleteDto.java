package com.xy.lucky.business.api.dto.relationship;

import com.xy.lucky.business.domain.dto.validation.ValidationGroups;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;

/**
 * 删除好友关系请求。
 */
@Data
@Schema(description = "删除好友请求")
public class FriendDeleteDto implements Serializable {

    @NotNull(message = "用户ID不能为空", groups = ValidationGroups.Delete.class)
    @Schema(description = "当前用户 ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long fromId;

    @NotNull(message = "好友ID不能为空", groups = ValidationGroups.Delete.class)
    @Schema(description = "待删除好友用户 ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long toId;
}
