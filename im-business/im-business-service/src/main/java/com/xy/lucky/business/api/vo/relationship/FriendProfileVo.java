package com.xy.lucky.business.api.vo.relationship;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.io.Serializable;

/**
 * 好友/用户搜索结果 API 响应。
 */
@Data
@Accessors(chain = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "好友资料响应")
public class FriendProfileVo implements Serializable {

    @Schema(description = "当前用户 ID")
    private Long userId;

    @Schema(description = "好友用户 ID")
    private Long friendId;

    @Schema(description = "昵称")
    private String name;

    @Schema(description = "我给该好友设的备注（私有，仅本人可见；未设为空）。显示口径：remark > name")
    private String remark;

    @Schema(description = "头像")
    private String avatar;

    @Schema(description = "性别")
    private Integer gender;

    @Schema(description = "所在地")
    private String location;

    @Schema(description = "拉黑状态")
    private Integer isBlacklisted;

    @Schema(description = "是否好友：1 是，2 否")
    private Integer flag;

    @Schema(description = "生日")
    private String birthday;

    @Schema(description = "个性签名")
    private String selfSignature;

    @Schema(description = "关系序列号")
    private Long sequence;
}
