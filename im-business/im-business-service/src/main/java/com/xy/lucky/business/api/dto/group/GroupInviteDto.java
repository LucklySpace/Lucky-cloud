package com.xy.lucky.business.api.dto.group;

import com.xy.lucky.business.api.validation.ValidationGroups;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

import java.io.Serializable;
import java.util.List;

/**
 * 群邀请 / 入群审批入参。
 */
@Data
@Accessors(chain = true)
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "群邀请请求")
public class GroupInviteDto implements Serializable {

    @Schema(description = "群组 ID")
    private Long groupId;

    @NotNull(message = "用户ID不能为空")
    @Schema(description = "当前操作者用户 ID")
    private Long userId;

    @Schema(description = "群类型")
    private Integer groupType;

    @Schema(description = "被邀请用户 ID 列表（审批场景可选）")
    private List<Long> memberIds;

    @Size(max = 500, message = "邀请信息长度不能超过500个字符")
    @Schema(description = "邀请附言")
    private String message;

    @Schema(description = "邀请人用户 ID")
    private Long inviterId;

    @NotNull(message = "邀请请求ID不能为空", groups = {ValidationGroups.Approve.class})
    @Schema(description = "群申请单号")
    private Long requestId;

    @Schema(description = "处理人用户 ID")
    private Long verifierId;

    @Schema(description = "邀请来源编码")
    private Integer addSource;

    @NotNull(message = "审批状态不能为空", groups = {ValidationGroups.Approve.class})
    @Schema(description = "审批状态：0 待处理，1 同意，2 拒绝")
    private Integer approveStatus;

    @Schema(description = "管理员审核状态")
    private Integer verifierStatus;
}
