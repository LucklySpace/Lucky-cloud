package com.xy.lucky.business.api.dto.relationship;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;

/**
 * 用户搜索请求（关键词找人）。
 */
@Data
@Schema(description = "用户搜索请求")
public class FriendSearchDto implements Serializable {

    @NotBlank(message = "关键词不能为空")
    @Size(min = 2, max = 50, message = "关键词长度须在2到50个字符之间")
    @Schema(description = "昵称/账号等关键词")
    private String keyword;
}
