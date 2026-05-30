package com.xy.lucky.business.domain.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

import java.io.Serializable;


/**
 * 好友申请视图。
 */
@Data
@Accessors(chain = true)
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "好友申请视图")
public class FriendshipRequestVo implements Serializable {

    @Schema(description = "好友申请单号")
    private Long id;

    @Schema(description = "申请人用户 ID")
    private Long fromId;

    @Schema(description = "目标用户 ID")
    private Long toId;

    @Schema(description = "申请人昵称")
    private String name;

    @Schema(description = "申请人头像")
    private String avatar;

    @Schema(description = "申请消息")
    private String message;

    @Schema(description = "申请创建时间")
    private Long createTime;

    @Schema(description = "审批状态")
    private Integer approveStatus;

}
