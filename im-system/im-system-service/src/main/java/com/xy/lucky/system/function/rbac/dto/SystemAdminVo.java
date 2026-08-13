package com.xy.lucky.system.function.rbac.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;

public final class SystemAdminVo {

    public static final String OFFSET_DATE_TIME_PATTERN = "yyyy-MM-dd HH:mm:ss";

    private SystemAdminVo() {
    }

    @Schema(description = "系统用户")
    public record User(
            @Schema(description = "用户ID") Long id,
            @Schema(description = "用户名") String username,
            @Schema(description = "邮箱") String email,
            @Schema(description = "昵称") String nickname,
            @Schema(description = "部门ID") Long departmentId,
            @Schema(description = "状态：1启用/0禁用") Integer status,
            @Schema(description = "令牌版本") Integer tokenVersion,
            @JsonFormat(pattern = OFFSET_DATE_TIME_PATTERN)
            @Schema(description = "最近登录时间", type = "string", example = "2026-07-13 10:20:30") OffsetDateTime lastLoginAt,
            @Schema(description = "最近登录IP") String lastLoginIp,
            @JsonFormat(pattern = OFFSET_DATE_TIME_PATTERN)
            @Schema(description = "创建时间", type = "string", example = "2026-07-13 10:20:30") OffsetDateTime createdAt,
            @JsonFormat(pattern = OFFSET_DATE_TIME_PATTERN)
            @Schema(description = "更新时间", type = "string", example = "2026-07-13 10:20:30") OffsetDateTime updatedAt,
            @Schema(description = "删除标记") Integer deleted
    ) {
    }

    @Schema(description = "后台登录设备")
    public record LoginDevice(
            @Schema(description = "记录ID") Long id,
            @Schema(description = "用户ID") Long userId,
            @Schema(description = "设备Key") String deviceKey,
            @Schema(description = "设备指纹") String deviceFingerprint,
            @Schema(description = "设备类型") String deviceType,
            @Schema(description = "系统名称") String osName,
            @Schema(description = "浏览器名称") String browserName,
            @Schema(description = "客户端IP") String clientIp,
            @Schema(description = "User-Agent") String userAgent,
            @JsonFormat(pattern = OFFSET_DATE_TIME_PATTERN)
            @Schema(description = "首次登录时间", type = "string", example = "2026-07-13 10:20:30") OffsetDateTime firstLoginAt,
            @JsonFormat(pattern = OFFSET_DATE_TIME_PATTERN)
            @Schema(description = "最近登录时间", type = "string", example = "2026-07-13 10:20:30") OffsetDateTime lastLoginAt,
            @Schema(description = "登录次数") Long loginCount,
            @JsonFormat(pattern = OFFSET_DATE_TIME_PATTERN)
            @Schema(description = "创建时间", type = "string", example = "2026-07-13 10:20:30") OffsetDateTime createdAt,
            @JsonFormat(pattern = OFFSET_DATE_TIME_PATTERN)
            @Schema(description = "更新时间", type = "string", example = "2026-07-13 10:20:30") OffsetDateTime updatedAt,
            @Schema(description = "删除标记") Integer deleted
    ) {
    }

    @Schema(description = "系统角色")
    public record Role(
            @Schema(description = "角色ID") Long id,
            @Schema(description = "角色编码") String code,
            @Schema(description = "角色名称") String name,
            @Schema(description = "权限JSON") String permissions,
            @Schema(description = "是否内置") Integer builtIn,
            @JsonFormat(pattern = OFFSET_DATE_TIME_PATTERN)
            @Schema(description = "创建时间", type = "string", example = "2026-07-13 10:20:30") OffsetDateTime createdAt,
            @JsonFormat(pattern = OFFSET_DATE_TIME_PATTERN)
            @Schema(description = "更新时间", type = "string", example = "2026-07-13 10:20:30") OffsetDateTime updatedAt,
            @Schema(description = "删除标记") Integer deleted
    ) {
    }

    @Schema(description = "系统菜单")
    public record Menu(
            @Schema(description = "菜单ID") Long id,
            @Schema(description = "父菜单ID") Long parentId,
            @Schema(description = "菜单编码") String code,
            @Schema(description = "菜单名称") String name,
            @Schema(description = "菜单类型") String menuType,
            @Schema(description = "权限标识") String permission,
            @Schema(description = "路由路径") String routePath,
            @Schema(description = "图标") String icon,
            @Schema(description = "分组编码") String groupCode,
            @Schema(description = "作用域") String scope,
            @Schema(description = "排序") Integer sortOrder,
            @Schema(description = "状态：1启用/0禁用") Integer status,
            @JsonFormat(pattern = OFFSET_DATE_TIME_PATTERN)
            @Schema(description = "创建时间", type = "string", example = "2026-07-13 10:20:30") OffsetDateTime createdAt,
            @JsonFormat(pattern = OFFSET_DATE_TIME_PATTERN)
            @Schema(description = "更新时间", type = "string", example = "2026-07-13 10:20:30") OffsetDateTime updatedAt,
            @Schema(description = "删除标记") Integer deleted
    ) {
    }
}
