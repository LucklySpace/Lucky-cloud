package com.xy.lucky.system.function.security.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.framework.auth.RequirePermission;
import com.xy.lucky.system.function.security.convert.SecurityAdminConvert;
import com.xy.lucky.system.function.security.dto.BlacklistQuery;
import com.xy.lucky.system.function.security.dto.SecurityAdminRequest;
import com.xy.lucky.system.function.security.dto.SecurityAdminVo;
import com.xy.lucky.system.function.security.dto.UserDeviceQuery;
import com.xy.lucky.system.function.security.service.SecurityAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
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
@RequestMapping("/api/{version}/im-admin/security")
@Tag(name = "ImSecurityAdmin", description = "登录设备与黑名单风控后台管理")
@RequirePermission("im:security")
public class SecurityAdminController {

    private final SecurityAdminService securityAdminService;
    private final SecurityAdminConvert securityAdminConvert;

    @PostMapping("/devices/page")
    @Operation(summary = "分页查询登录设备")
    public Page<SecurityAdminVo.Device> pageDevices(@Valid @RequestBody UserDeviceQuery query) {
        log.debug("分页查询登录设备: event=system.security action=list-device status=received pageNum={} pageSize={}", query.pageNum(), query.pageSize());
        return securityAdminConvert.toDevicePage(securityAdminService.pageDevices(query));
    }

    @DeleteMapping("/devices/{deviceId}")
    @Operation(summary = "删除登录设备（强制下线/解绑）")
    public Boolean deleteDevice(@PathVariable @NotNull Long deviceId) {
        log.info("删除登录设备: event=system.security action=delete-device status=received deviceId={}", deviceId);
        return securityAdminService.deleteDevice(deviceId);
    }

    @PostMapping("/devices/batch-delete")
    @Operation(summary = "批量删除登录设备（强制下线/解绑）")
    public Boolean batchDeleteDevices(@Valid @RequestBody SecurityAdminRequest.BatchDelete request) {
        log.info("批量删除登录设备: event=system.security action=delete-device status=received count={}", request.ids() == null ? 0 : request.ids().size());
        return securityAdminService.deleteDevices(request.ids());
    }

    @PutMapping("/devices/status")
    @Operation(summary = "启用或禁用登录设备")
    public Boolean updateDeviceStatus(@Valid @RequestBody SecurityAdminRequest.DeviceStatus request) {
        log.info("启用或禁用登录设备: event=system.security action=update-device-status status=received deviceId={} deviceStatus={}", request.deviceId(), request.status());
        return securityAdminService.updateDeviceStatus(securityAdminConvert.toPo(request));
    }

    @PostMapping("/blacklist/page")
    @Operation(summary = "分页查询黑名单")
    public Page<SecurityAdminVo.Blacklist> pageBlacklist(@Valid @RequestBody BlacklistQuery query) {
        log.debug("分页查询黑名单: event=system.security action=list-blacklist status=received pageNum={} pageSize={}", query.pageNum(), query.pageSize());
        return securityAdminConvert.toBlacklistPage(securityAdminService.pageBlacklist(query));
    }

    @PutMapping("/blacklist")
    @Operation(summary = "新增或更新黑名单")
    public Boolean saveBlacklist(@Valid @RequestBody SecurityAdminRequest.SaveBlacklist request) {
        log.info("新增或更新黑名单: event=system.security action=save-blacklist status=received id={}", request.id());
        return securityAdminService.saveBlacklist(securityAdminConvert.toPo(request));
    }

    @DeleteMapping("/blacklist/{id}")
    @Operation(summary = "解除黑名单")
    public Boolean deleteBlacklist(@PathVariable @NotNull Long id) {
        log.info("解除黑名单: event=system.security action=delete-blacklist status=received id={}", id);
        return securityAdminService.deleteBlacklist(id);
    }

    @PostMapping("/blacklist/batch-delete")
    @Operation(summary = "批量解除黑名单")
    public Boolean batchDeleteBlacklist(@Valid @RequestBody SecurityAdminRequest.BatchDelete request) {
        log.info("批量解除黑名单: event=system.security action=delete-blacklist status=received count={}", request.ids() == null ? 0 : request.ids().size());
        return securityAdminService.deleteBlacklist(request.ids());
    }
}
