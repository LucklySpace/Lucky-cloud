package com.xy.lucky.business.domain.vo;


import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

/**
 * 群成员视图，聚合群成员记录与用户资料信息。
 */
@Data
@Accessors(chain = true)
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "群成员视图")
public class GroupMemberVo {

    @Schema(description = "成员用户 ID")
    private Long userId;

    @Schema(description = "成员昵称")
    private String name;

    @Schema(description = "成员头像")
    private String avatar;

    @Schema(description = "成员性别")
    private Integer gender;

    @Schema(description = "成员生日")
    private String birthDay;

    @Schema(description = "成员所在地")
    private String location;

    @Schema(description = "成员个性签名")
    private String selfSignature;

    @Schema(description = "成员禁言状态，1 表示正常，0 表示被禁言")
    private Integer mute;

    @Schema(description = "群昵称")
    private String alias;

    @Schema(description = "群角色，0 群主，1 管理员，2 普通成员")
    private Integer role;

    @Schema(description = "入群来源")
    private String joinType;

}
