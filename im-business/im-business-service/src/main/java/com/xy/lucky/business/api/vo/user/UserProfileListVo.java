package com.xy.lucky.business.api.vo.user;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

/**
 * 用户列表查询响应。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "用户列表响应")
public class UserProfileListVo implements Serializable {

    @Schema(description = "用户资料条目")
    private List<UserProfileVo> items;
}
