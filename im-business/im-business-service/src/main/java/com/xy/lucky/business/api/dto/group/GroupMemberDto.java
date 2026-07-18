package com.xy.lucky.business.api.dto.group;

import com.xy.lucky.business.api.validation.ValidationGroups;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

import java.io.Serializable;

/**
 * 群成员操作入参。
 */
@Data
@Accessors(chain = true)
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "群成员操作请求")
public class GroupMemberDto implements Serializable {

    @NotNull(message = "群组ID不能为空")
    @Schema(description = "群组 ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long groupId;

    @NotNull(message = "用户ID不能为空")
    @Schema(description = "操作者用户 ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long userId;

    @NotNull(message = "目标用户ID不能为空", groups = {
            ValidationGroups.KickMember.class, ValidationGroups.SetAdmin.class,
            ValidationGroups.TransferOwner.class, ValidationGroups.MuteMember.class
    })
    @Schema(description = "目标用户 ID")
    private Long targetUserId;

    @NotNull(message = "角色不能为空", groups = {ValidationGroups.SetAdmin.class})
    @Schema(description = "成员角色")
    private Integer role;

    @NotNull(message = "禁言状态不能为空", groups = {ValidationGroups.MuteMember.class})
    @Schema(description = "禁言状态：0 禁言，1 正常")
    private Integer mute;

    @Schema(description = "禁言时长（秒）")
    private Long muteDuration;

    @Size(max = 50, message = "群内昵称长度不能超过50个字符")
    @Schema(description = "群内昵称（公开，全群可见）；不传=不改，空串=清空")
    private String groupNickname;

    @Size(max = 200, message = "群备注长度不能超过200个字符")
    @Schema(description = "群备注（私有，仅本人可见）；不传=不改，空串=清空")
    private String remark;
}
