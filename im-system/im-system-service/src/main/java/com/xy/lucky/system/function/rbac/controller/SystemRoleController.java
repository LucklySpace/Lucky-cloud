package com.xy.lucky.system.function.rbac.controller;

import com.xy.lucky.system.framework.auth.RequirePermission;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.function.rbac.convert.SystemAdminConvert;
import com.xy.lucky.system.function.rbac.dto.PageQuery;
import com.xy.lucky.system.function.rbac.dto.SystemAdminVo;
import com.xy.lucky.system.function.rbac.dto.SysRoleRequest;
import com.xy.lucky.system.function.rbac.service.SystemAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/{version}/system/roles")
@Tag(name = "SystemRole", description = "系统角色与权限管理")
@RequirePermission("system:role")
public class SystemRoleController {

    private final SystemAdminService systemAdminService;
    private final SystemAdminConvert systemAdminConvert;

    @PostMapping("/page")
    @Operation(summary = "分页查询系统角色")
    public Page<SystemAdminVo.Role> page(@Valid @RequestBody PageQuery query) {
        log.debug("分页查询系统角色: event=system.role action=list status=received pageNum={} pageSize={}", query.pageNum(), query.pageSize());
        return systemAdminConvert.toRolePage(systemAdminService.pageRoles(query));
    }

    @PostMapping
    @Operation(summary = "创建系统角色")
    public SystemAdminVo.Role create(@Valid @RequestBody SysRoleRequest request) {
        log.info("创建系统角色: event=system.role action=create status=received code={} permissionCount={}", request.code(), request.permissions() == null ? 0 : request.permissions().size());
        return systemAdminConvert.toVo(systemAdminService.saveRole(request));
    }

    @PutMapping
    @Operation(summary = "更新系统角色")
    public SystemAdminVo.Role update(@Valid @RequestBody SysRoleRequest request) {
        log.info("更新系统角色: event=system.role action=update status=received roleId={} permissionCount={}", request.id(), request.permissions() == null ? 0 : request.permissions().size());
        return systemAdminConvert.toVo(systemAdminService.saveRole(request));
    }

    @DeleteMapping("/{roleId}")
    @Operation(summary = "删除系统角色")
    public Boolean delete(@PathVariable @NotNull @Positive Long roleId) {
        log.info("删除系统角色: event=system.role action=delete status=received roleId={}", roleId);
        return systemAdminService.deleteRole(roleId);
    }
}
