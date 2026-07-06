package com.xy.lucky.business.api.vo.group;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.io.Serializable;

@Data
@Accessors(chain = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "群入群/邀请申请项")
public class GroupInviteRequestItemVo implements Serializable {

    @Schema(description = "申请单号")
    private Long requestId;

    @Schema(description = "群组 ID")
    private Long groupId;

    @Schema(description = "申请人/被邀请人 ID")
    private Long applyUserId;

    @Schema(description = "申请人昵称")
    private String applyUserName;

    @Schema(description = "申请人头像")
    private String applyUserAvatar;

    @Schema(description = "申请说明")
    private String message;

    @Schema(description = "审批状态：0 待处理，1 已同意，2 已拒绝")
    private Integer approveStatus;

    @Schema(description = "创建时间（毫秒时间戳）")
    private Long createTime;

    @Schema(description = "处理时间（毫秒时间戳）")
    private Long handleTime;
}
