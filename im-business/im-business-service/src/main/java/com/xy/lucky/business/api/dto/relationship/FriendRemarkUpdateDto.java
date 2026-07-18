package com.xy.lucky.business.api.dto.relationship;

import com.xy.lucky.business.api.validation.ValidationGroups;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;

/**
 * 修改好友备注请求。备注私有——只有 fromId 本人可见，被备注方无感知。
 */
@Data
@Schema(description = "修改好友备注请求")
public class FriendRemarkUpdateDto implements Serializable {

    @NotNull(message = "用户ID不能为空", groups = ValidationGroups.Update.class)
    @Schema(description = "当前用户 ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long fromId;

    @NotNull(message = "好友ID不能为空", groups = ValidationGroups.Update.class)
    @Schema(description = "好友用户 ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long toId;

    @Size(max = 50, message = "备注长度不能超过50个字符")
    @Schema(description = "好友备注；不传或传空串表示清空备注")
    private String remark;
}
