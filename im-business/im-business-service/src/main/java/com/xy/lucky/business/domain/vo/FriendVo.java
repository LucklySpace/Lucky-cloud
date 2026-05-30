package com.xy.lucky.business.domain.vo;


import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;


/**
 * 好友资料视图。
 */
@Data
@Accessors(chain = true)
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "好友资料视图")
public class FriendVo {

    @Schema(description = "当前用户 ID")
    private Long userId;

    @Schema(description = "好友用户 ID")
    private Long friendId;

    @Schema(description = "好友昵称")
    private String name;

    @Schema(description = "好友备注别名")
    private String alias;

    @Schema(description = "好友头像")
    private String avatar;

    @Schema(description = "好友性别")
    private Integer gender;

    @Schema(description = "好友所在地")
    private String location;

    @Schema(description = "拉黑状态，1 正常，2 拉黑")
    private Integer black;

    @Schema(description = "好友关系状态，1 是好友，2 非好友")
    private Integer flag;

    @Schema(description = "好友生日")
    private String birthDay;

    @Schema(description = "好友个性签名")
    private String selfSignature;

    @Schema(description = "关系序列号")
    private Long sequence;

}
