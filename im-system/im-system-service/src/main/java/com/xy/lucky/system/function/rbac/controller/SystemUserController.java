package com.xy.lucky.system.function.rbac.controller;

import com.xy.lucky.system.framework.auth.RequirePermission;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.function.rbac.convert.SystemAdminConvert;
import com.xy.lucky.system.function.rbac.dto.AssignRolesRequest;
import com.xy.lucky.system.function.rbac.dto.PageQuery;
import com.xy.lucky.system.function.rbac.dto.SysLoginDeviceRequest;
import com.xy.lucky.system.function.rbac.dto.SystemAdminVo;
import com.xy.lucky.system.function.rbac.dto.SysUserDetailVo;
import com.xy.lucky.system.function.rbac.dto.SysUserRequest;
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
import org.springframework.web.bind.annotation.GetMapping;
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
@RequestMapping("/api/{version}/system/users")
@Tag(name = "SystemUser", description = "系统用户与授权管理")
@RequirePermission("system:user")
public class SystemUserController {

    private final SystemAdminService systemAdminService;
    private final SystemAdminConvert systemAdminConvert;

    @PostMapping("/page")
    @Operation(summary = "分页查询系统用户")
    public Page<SystemAdminVo.User> page(@Valid @RequestBody PageQuery query) {
        log.debug("分页查询系统用户: event=system.user action=list status=received pageNum={} pageSize={}", query.pageNum(), query.pageSize());
        return systemAdminConvert.toUserPage(systemAdminService.pageUsers(query));
    }

    @PostMapping("/login-devices/page")
    @Operation(summary = "分页查询后台登录设备记录")
    public Page<SystemAdminVo.LoginDevice> pageLoginDevices(@Valid @RequestBody PageQuery query) {
        log.debug("分页查询后台登录设备记录: event=system.user action=list-login-device status=received pageNum={} pageSize={}", query.pageNum(), query.pageSize());
        return systemAdminConvert.toLoginDevicePage(systemAdminService.pageLoginDevices(query));
    }

    @PostMapping("/login-devices/batch-delete")
    @Operation(summary = "批量删除后台登录设备记录")
    public Boolean deleteLoginDevices(@Valid @RequestBody SysLoginDeviceRequest.BatchDelete request) {
        log.info("批量删除后台登录设备记录: event=system.user action=delete-login-device status=received count={}", request.ids() == null ? 0 : request.ids().size());
        return systemAdminService.deleteLoginDevices(request.ids());
    }

    @GetMapping("/{userId}")
    @Operation(summary = "查询用户详情、角色、权限和菜单")
    public SysUserDetailVo detail(@PathVariable @NotNull @Positive Long userId) {
        log.debug("查询系统用户详情: event=system.user action=query status=received userId={}", userId);
        return systemAdminService.getUserDetail(userId);
    }

    @PostMapping
    @Operation(summary = "创建系统用户")
    public SystemAdminVo.User create(@Valid @RequestBody SysUserRequest request) {
        log.info("创建系统用户: event=system.user action=create status=received status={}", request.status());
        return systemAdminConvert.toVo(systemAdminService.saveUser(request));
    }

    @PutMapping
    @Operation(summary = "更新系统用户")
    public SystemAdminVo.User update(@Valid @RequestBody SysUserRequest request) {
        log.info("更新系统用户: event=system.user action=update status=received userId={} status={}", request.id(), request.status());
        return systemAdminConvert.toVo(systemAdminService.saveUser(request));
    }

    @DeleteMapping("/{userId}")
    @Operation(summary = "删除系统用户")
    public Boolean delete(@PathVariable @NotNull @Positive Long userId) {
        log.info("删除系统用户: event=system.user action=delete status=received userId={}", userId);
        return systemAdminService.deleteUser(userId);
    }

    @PutMapping("/roles")
    @Operation(summary = "给系统用户分配系统角色")
    public Boolean assignRoles(@Valid @RequestBody AssignRolesRequest request) {
        log.info("给系统用户分配角色: event=system.user action=assign-roles status=received userId={} roleCount={}", request.userId(), request.roleIds() == null ? 0 : request.roleIds().size());
        return systemAdminService.assignRoles(request);
    }
}
