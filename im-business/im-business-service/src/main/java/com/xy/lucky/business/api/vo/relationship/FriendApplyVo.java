package com.xy.lucky.business.api.vo.relationship;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "发起好友申请响应")
public class FriendApplyVo implements Serializable {

    @Schema(description = "申请单号（字符串形式）")
    private String applyId;
}
