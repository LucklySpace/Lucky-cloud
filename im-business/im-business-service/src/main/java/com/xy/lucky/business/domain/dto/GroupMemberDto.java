package com.xy.lucky.business.domain.dto;

import com.xy.lucky.business.domain.dto.validation.ValidationGroups;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

import java.io.Serializable;

/**
 * 群成员 DTO
 *
 * @author xy
 */
@Data
@Accessors(chain = true)
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "群成员操作入参")
public class GroupMemberDto implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotNull(message = "群组ID不能为空", groups = {
            ValidationGroups.Query.class, ValidationGroups.Update.class,
            ValidationGroups.KickMember.class, ValidationGroups.SetAdmin.class,
            ValidationGroups.TransferOwner.class, ValidationGroups.MuteMember.class
    })
    @Schema(description = "群组 ID")
    private Long groupId;

    @NotNull(message = "操作者ID不能为空", groups = {
            ValidationGroups.KickMember.class, ValidationGroups.SetAdmin.class,
            ValidationGroups.TransferOwner.class, ValidationGroups.MuteMember.class
    })
    @Schema(description = "操作者用户 ID（群主或管理员）")
    private Long userId;

    @NotNull(message = "目标用户ID不能为空", groups = {
            ValidationGroups.KickMember.class, ValidationGroups.SetAdmin.class,
            ValidationGroups.TransferOwner.class, ValidationGroups.MuteMember.class
    })
    @Schema(description = "目标用户 ID（被操作的成员）")
    private Long targetUserId;

    @NotNull(message = "角色不能为空", groups = {ValidationGroups.SetAdmin.class})
    @Schema(description = "业务侧成员角色，0 群主，1 管理员，2 普通成员，3 禁言成员，4 已移除成员")
    private Integer role;

    @NotNull(message = "禁言状态不能为空", groups = {ValidationGroups.MuteMember.class})
    @Schema(description = "成员禁言状态，0 禁言，1 正常")
    private Integer mute;

    @Schema(description = "禁言时长（秒），0 表示永久禁言")
    private Long muteDuration;

    @Size(max = 50, message = "群内昵称长度不能超过50个字符")
    @Schema(description = "群内昵称")
    private String alias;

    @Size(max = 200, message = "群备注长度不能超过200个字符")
    @Schema(description = "群备注")
    private String remark;
}
