package com.xy.lucky.business.api.dto.group;

import com.xy.lucky.business.api.validation.ValidationGroups;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

import java.io.Serializable;

/**
 * 查询群入群/邀请申请列表。
 */
@Data
@Accessors(chain = true)
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "群申请列表查询")
public class GroupInviteListQueryDto implements Serializable {

    @NotNull(message = "群组ID不能为空", groups = {ValidationGroups.Query.class})
    @Schema(description = "群组 ID")
    private Long groupId;

    @NotNull(message = "用户ID不能为空")
    @Schema(description = "操作者用户 ID（群主或管理员）", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long userId;

    @Schema(description = "筛选状态：0 待处理，1 已同意，2 已拒绝；默认 0")
    private Integer inviteStatus;
}
