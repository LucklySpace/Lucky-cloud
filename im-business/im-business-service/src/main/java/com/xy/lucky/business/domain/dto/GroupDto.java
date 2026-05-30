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
 * 群组 DTO
 *
 * @author xy
 */
@Data
@Accessors(chain = true)
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "群组入参")
public class GroupDto implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotNull(message = "群组ID不能为空", groups = {
            ValidationGroups.Query.class, ValidationGroups.Update.class,
            ValidationGroups.Delete.class, ValidationGroups.SetJoinMode.class,
            ValidationGroups.MuteAll.class, ValidationGroups.DismissGroup.class
    })
    @Schema(description = "群组 ID")
    private Long groupId;

    @NotNull(message = "用户ID不能为空", groups = {
            ValidationGroups.Update.class, ValidationGroups.Delete.class,
            ValidationGroups.SetJoinMode.class, ValidationGroups.MuteAll.class,
            ValidationGroups.DismissGroup.class
    })
    @Schema(description = "操作者用户 ID")
    private Long userId;

    @Size(max = 50, message = "群名称长度不能超过50个字符")
    @Schema(description = "群名称")
    private String groupName;

    @Size(max = 500, message = "群头像URL长度不能超过500个字符")
    @Schema(description = "群头像 URL")
    private String avatar;

    @Size(max = 500, message = "群简介长度不能超过500个字符")
    @Schema(description = "群简介，对应群备注语义")
    private String introduction;

    @Size(max = 500, message = "群公告长度不能超过500个字符")
    @Schema(description = "群公告内容，写入置顶公告表")
    private String notification;

    @NotNull(message = "加入方式不能为空", groups = {ValidationGroups.SetJoinMode.class})
    @Schema(description = "业务侧入群方式，0 禁止申请，1 需要审批，2 自由加入")
    private Integer applyJoinType;

    @NotNull(message = "全员禁言状态不能为空", groups = {ValidationGroups.MuteAll.class})
    @Schema(description = "全员禁言开关，0 开启全员禁言，1 关闭全员禁言")
    private Integer muteAll;

    @Schema(description = "群类型，0 公开群，1 私有群")
    private Integer groupType;

    @Schema(description = "业务侧群状态，0 解散，1 正常")
    private Integer status;
}
