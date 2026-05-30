package com.xy.lucky.business.api.dto.user;

import com.xy.lucky.business.domain.dto.validation.ValidationGroups;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;

/**
 * 查询用户列表请求。
 *
 * <p>IM 场景：管理端或业务侧按用户 ID 拉取资料快照（当前实现为单用户查询的列表包装）。
 */
@Data
@Schema(description = "用户列表查询请求")
public class UserListDto implements Serializable {

    @NotNull(message = "用户ID不能为空", groups = ValidationGroups.Query.class)
    @Schema(description = "目标用户 ID", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long userId;
}
