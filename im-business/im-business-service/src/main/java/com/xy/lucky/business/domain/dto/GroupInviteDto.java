package com.xy.lucky.business.domain.dto;

import com.xy.lucky.business.domain.dto.validation.ValidationGroups;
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
 * 群邀请 DTO
 *
 * @author xy
 */
@Data
@Accessors(chain = true)
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "群邀请与群申请入参")
public class GroupInviteDto implements Serializable {

    private static final long serialVersionUID = 1L;

    @Schema(description = "群组 ID")
    private Long groupId;

    @NotNull(message = "用户ID不能为空")
    @Schema(description = "当前操作者用户 ID")
    private Long userId;

    @Schema(description = "群组 ID")
    private Integer groupType;

    @NotEmpty(message = "被邀请用户列表不能为空", groups = {ValidationGroups.Create.class})
    @Schema(description = "被邀请用户 ID 列表")
    private List<Long> memberIds;

    @NotNull(message = "邀请类型不能为空")
    @Schema(description = "邀请类型，对应消息内容类型编码")
    private Integer type;

    @Size(max = 500, message = "邀请信息长度不能超过500个字符")
    @Schema(description = "邀请附言或申请说明")
    private String message;

    @Size(max = 50, message = "群名称长度不能超过50个字符")
    @Schema(description = "新建群时的群名称")
    private String groupName;

    @Schema(description = "邀请人用户 ID")
    private Long inviterId;

    @NotNull(message = "邀请请求ID不能为空", groups = {ValidationGroups.Approve.class})
    @Schema(description = "群申请单号")
    private Long requestId;

    @Schema(description = "处理人用户 ID（群主或管理员）")
    private Long verifierId;

    @Schema(description = "邀请来源编码")
    private Integer addSource;

    @NotNull(message = "审批状态不能为空", groups = {ValidationGroups.Approve.class})
    @Schema(description = "审批状态，0 待处理，1 同意，2 拒绝")
    private Integer approveStatus;

    @Schema(description = "管理员审核状态，0 待处理，1 同意，2 拒绝")
    private Integer verifierStatus;
}
