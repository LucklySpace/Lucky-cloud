package com.xy.lucky.business.api.vo.relationship;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.io.Serializable;

/**
 * 群摘要（关系链中的「我的群」列表项）。
 */
@Data
@Accessors(chain = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "群摘要响应")
public class GroupSummaryVo implements Serializable {

    @Schema(description = "群 ID")
    private Long groupId;

    @Schema(description = "群主 ID")
    private Long ownerId;

    @Schema(description = "群类型")
    private Integer groupType;

    @Schema(description = "群名称")
    private String groupName;

    @Schema(description = "群状态")
    private Integer groupStatus;

    @Schema(description = "全员禁言：1 正常，0 全员禁言")
    private Integer mute;

    @Schema(description = "入群方式：0 禁止，1 审批，2 自由")
    private Integer applyJoinType;

    @Schema(description = "群头像")
    private String avatar;

    @Schema(description = "成员数")
    private Integer memberCount;

    @Schema(description = "简介")
    private String introduction;

    @Schema(description = "置顶公告")
    private String notification;
}
