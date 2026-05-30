package com.xy.lucky.business.api.vo.user;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

import java.io.Serializable;

/**
 * 用户资料响应（客户端展示模型）。
 */
@Data
@Accessors(chain = true)
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "用户资料响应")
public class UserProfileVo implements Serializable {

    @Schema(description = "用户 ID")
    private Long userId;

    @Schema(description = "昵称")
    private String name;

    @Schema(description = "头像 URL")
    private String avatar;

    @Schema(description = "性别：0 未知，1 男，2 女")
    private Integer gender;

    @Schema(description = "生日 yyyy-MM-dd")
    private String birthday;

    @Schema(description = "地区")
    private String location;

    @Schema(description = "个性签名")
    private String selfSignature;
}
