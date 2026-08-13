package com.xy.lucky.system.function.rbac.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import com.xy.lucky.system.function.organization.dto.OrganizationVo;

import java.util.List;

@Schema(description = "系统用户详情")
public record SysUserDetailVo(
        @Schema(description = "用户基础信息") SystemAdminVo.User user,
        @Schema(description = "用户角色") List<SystemAdminVo.Role> roles,
        @Schema(description = "权限标识") List<String> permissions,
        @Schema(description = "菜单树") List<MenuTreeVo> menus,
        @Schema(description = "组织归属") OrganizationVo.UserAssignment organization
) {
}
