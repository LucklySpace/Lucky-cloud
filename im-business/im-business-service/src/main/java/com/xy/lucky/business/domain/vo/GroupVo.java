package com.xy.lucky.business.domain.vo;


import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

/**
 * 群详情视图，聚合群基础信息、群扩展配置与置顶公告。
 */
@Data
@Accessors(chain = true)
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "群详情视图")
public class GroupVo {

    @Schema(description = "群组 ID")
    private Long groupId;

    @Schema(description = "群主用户 ID")
    private Long ownerId;

    @Schema(description = "群类型")
    private Integer groupType;

    @Schema(description = "群名称")
    private String groupName;

    @Schema(description = "群状态")
    private Integer status;

    @Schema(description = "全员禁言状态，1 表示正常，0 表示全员禁言")
    private Integer mute;

    @Schema(description = "业务侧入群方式，0 禁止申请，1 需要审批，2 自由加入")
    private Integer applyJoinType;

    @Schema(description = "群头像")
    private String avatar;

    @Schema(description = "群成员数量")
    private Integer memberCount;

    @Schema(description = "群简介，对应群备注字段")
    private String introduction;

    @Schema(description = "当前置顶群公告")
    private String notification;

}
