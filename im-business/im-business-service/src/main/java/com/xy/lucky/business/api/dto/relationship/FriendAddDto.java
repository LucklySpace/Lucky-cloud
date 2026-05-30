package com.xy.lucky.business.api.dto.relationship;

import com.xy.lucky.business.domain.dto.validation.ValidationGroups;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;

/**
 * 发起好友申请请求。
 */
@Data
@Schema(description = "添加好友请求")
public class FriendAddDto implements Serializable {

    @NotNull(message = "请求者ID不能为空", groups = ValidationGroups.Create.class)
    @Schema(description = "申请人用户 ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long fromId;

    @NotNull(message = "目标用户ID不能为空", groups = ValidationGroups.Create.class)
    @Schema(description = "被添加用户 ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long toId;

    @Size(max = 500, message = "验证消息长度不能超过500个字符")
    @Schema(description = "验证消息")
    private String message;
}
