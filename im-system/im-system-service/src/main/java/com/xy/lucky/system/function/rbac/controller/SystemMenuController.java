package com.xy.lucky.system.function.rbac.controller;

import com.xy.lucky.system.framework.auth.RequirePermission;

import com.xy.lucky.system.function.rbac.convert.SystemAdminConvert;
import com.xy.lucky.system.function.rbac.dto.MenuTreeVo;
import com.xy.lucky.system.function.rbac.dto.SystemAdminVo;
import com.xy.lucky.system.function.rbac.dto.SysMenuRequest;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Slf4j
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/{version}/system/menus")
@Tag(name = "SystemMenu", description = "系统菜单与按钮权限管理")
@RequirePermission("system:menu")
public class SystemMenuController {

    private final SystemAdminService systemAdminService;
    private final SystemAdminConvert systemAdminConvert;

    @GetMapping
    @Operation(summary = "查询菜单列表")
    public List<SystemAdminVo.Menu> list(@RequestParam(value = "keyword", required = false) String keyword) {
        log.debug("查询菜单列表: event=system.menu action=list status=received keywordLen={}", keyword == null ? 0 : keyword.length());
        return systemAdminService.listMenus(keyword).stream().map(systemAdminConvert::toVo).toList();
    }

    @GetMapping("/tree")
    @Operation(summary = "查询菜单树")
    public List<MenuTreeVo> tree() {
        log.debug("查询菜单树: event=system.menu action=tree status=received");
        return systemAdminService.menuTree();
    }

    @PostMapping
    @Operation(summary = "创建菜单或按钮权限")
    public SystemAdminVo.Menu create(@Valid @RequestBody SysMenuRequest request) {
        log.info("创建菜单或按钮权限: event=system.menu action=create status=received code={} menuType={}", request.code(), request.menuType());
        return systemAdminConvert.toVo(systemAdminService.saveMenu(request));
    }

    @PutMapping
    @Operation(summary = "更新菜单或按钮权限")
    public SystemAdminVo.Menu update(@Valid @RequestBody SysMenuRequest request) {
        log.info("更新菜单或按钮权限: event=system.menu action=update status=received menuId={} menuType={}", request.id(), request.menuType());
        return systemAdminConvert.toVo(systemAdminService.saveMenu(request));
    }

    @DeleteMapping("/{menuId}")
    @Operation(summary = "删除菜单或按钮权限")
    public Boolean delete(@PathVariable @NotNull @Positive Long menuId) {
        log.info("删除菜单或按钮权限: event=system.menu action=delete status=received menuId={}", menuId);
        return systemAdminService.deleteMenu(menuId);
    }
}
