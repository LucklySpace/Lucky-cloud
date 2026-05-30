package com.xy.lucky.business.api.dto.relationship;

import com.xy.lucky.business.domain.dto.validation.ValidationGroups;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;

/**
 * 审批好友申请请求。
 */
@Data
@Schema(description = "审批好友请求")
public class FriendApproveDto implements Serializable {

    @NotNull(message = "请求ID不能为空", groups = ValidationGroups.Approve.class)
    @Schema(description = "好友申请单号（主键）", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long id;

    @NotNull(message = "审批状态不能为空", groups = ValidationGroups.Approve.class)
    @Schema(description = "0 待处理，1 同意，2 拒绝", requiredMode = Schema.RequiredMode.REQUIRED)
    private Integer approveStatus;
}
