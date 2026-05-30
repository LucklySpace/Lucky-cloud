package com.xy.lucky.business.api.vo.relationship;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.io.Serializable;

/**
 * 好友申请条目 API 响应。
 */
@Data
@Accessors(chain = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "好友申请响应")
public class FriendshipRequestVo implements Serializable {

    @Schema(description = "申请单号")
    private Long id;

    @Schema(description = "申请人 ID")
    private Long fromId;

    @Schema(description = "目标用户 ID")
    private Long toId;

    @Schema(description = "申请人昵称")
    private String name;

    @Schema(description = "申请人头像")
    private String avatar;

    @Schema(description = "申请消息")
    private String message;

    @Schema(description = "创建时间（毫秒时间戳，可选）")
    private Long createTime;

    @Schema(description = "审批状态")
    private Integer approveStatus;
}
