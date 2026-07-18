package com.xy.lucky.system.function.rbac.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SysMenuRequest(
        Long id,
        Long parentId,
        @NotBlank @Size(max = 128) String code,
        @NotBlank @Size(max = 128) String name,
        @NotBlank @Size(max = 16) String menuType,
        @Size(max = 64) String permission,
        @Size(max = 256) String routePath,
        @Size(max = 64) String icon,
        @Size(max = 64) String groupCode,
        @Size(max = 16) String scope,
        Integer sortOrder,
        Integer status
) {
}
