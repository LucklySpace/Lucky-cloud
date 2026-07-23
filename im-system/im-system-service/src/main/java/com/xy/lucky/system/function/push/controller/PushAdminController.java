package com.xy.lucky.system.function.push.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.framework.auth.RequirePermission;
import com.xy.lucky.system.function.push.convert.PushAdminConvert;
import com.xy.lucky.system.function.push.dto.PushAdminRequest;
import com.xy.lucky.system.function.push.dto.PushAdminVo;
import com.xy.lucky.system.function.push.dto.PushQuery;
import com.xy.lucky.system.function.push.service.PushAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/{version}/im-admin/push")
@Tag(name = "PushAdmin", description = "离线推送后台管理")
@RequirePermission("im:push")
public class PushAdminController {
    private final PushAdminService pushAdminService;
    private final PushAdminConvert pushAdminConvert;

    @GetMapping("/overview")
    @Operation(summary = "推送概览")
    public PushAdminVo.Overview overview() {
        return pushAdminService.overview();
    }

    @GetMapping("/providers")
    @Operation(summary = "推送通道配置摘要", description = "只返回启用状态和配置完整性，不返回密钥、Token、p8 或 service-account 内容")
    public List<PushAdminVo.Provider> providers() {
        return pushAdminService.listProviders();
    }

    @PostMapping("/devices/page")
    @Operation(summary = "推送设备分页")
    public Page<PushAdminVo.Device> pageDevices(@Valid @RequestBody PushQuery query) {
        return pushAdminConvert.toDevicePage(pushAdminService.pageDevices(query));
    }

    @PutMapping("/devices/status")
    @Operation(summary = "变更推送设备状态")
    public Boolean changeDeviceStatus(@Valid @RequestBody PushAdminRequest.DeviceStatus request) {
        return pushAdminService.changeDeviceStatus(request);
    }

    @PutMapping("/devices/invalidate")
    @Operation(summary = "标记推送设备失效")
    public Boolean invalidateDevice(@Valid @RequestBody PushAdminRequest.DeviceInvalidate request) {
        return pushAdminService.invalidateDevice(request);
    }

    @DeleteMapping("/devices/{id}")
    @Operation(summary = "删除推送设备")
    public Boolean deleteDevice(@PathVariable @NotNull Long id) {
        return pushAdminService.deleteDevice(id);
    }

    @PostMapping("/devices/batch-delete")
    @Operation(summary = "批量删除推送设备")
    public Boolean batchDeleteDevices(@Valid @RequestBody PushAdminRequest.BatchDelete request) {
        return pushAdminService.deleteDevices(request.ids());
    }

    @PostMapping("/tasks/page")
    @Operation(summary = "推送任务分页")
    public Page<PushAdminVo.Task> pageTasks(@Valid @RequestBody PushQuery query) {
        return pushAdminConvert.toTaskPage(pushAdminService.pageTasks(query));
    }

    @PutMapping("/tasks/retry")
    @Operation(summary = "重试推送任务")
    public Boolean retryTask(@Valid @RequestBody PushAdminRequest.TaskAction request) {
        return pushAdminService.retryTask(request);
    }

    @PutMapping("/tasks/cancel")
    @Operation(summary = "取消推送任务")
    public Boolean cancelTask(@Valid @RequestBody PushAdminRequest.TaskAction request) {
        return pushAdminService.cancelTask(request);
    }

    @DeleteMapping("/tasks/{id}")
    @Operation(summary = "删除推送任务")
    public Boolean deleteTask(@PathVariable @NotNull Long id) {
        return pushAdminService.deleteTask(id);
    }

    @PostMapping("/tasks/batch-delete")
    @Operation(summary = "批量删除推送任务")
    public Boolean batchDeleteTasks(@Valid @RequestBody PushAdminRequest.BatchDelete request) {
        return pushAdminService.deleteTasks(request.ids());
    }

    @PostMapping("/attempts/page")
    @Operation(summary = "推送投递记录分页")
    public Page<PushAdminVo.Attempt> pageAttempts(@Valid @RequestBody PushQuery query) {
        return pushAdminConvert.toAttemptPage(pushAdminService.pageAttempts(query));
    }

    @PostMapping("/attempts/batch-delete")
    @Operation(summary = "批量删除推送投递记录")
    public Boolean batchDeleteAttempts(@Valid @RequestBody PushAdminRequest.BatchDelete request) {
        return pushAdminService.deleteAttempts(request.ids());
    }

    @PostMapping("/templates/page")
    @Operation(summary = "推送模板分页")
    public Page<PushAdminVo.Template> pageTemplates(@Valid @RequestBody PushQuery query) {
        return pushAdminConvert.toTemplatePage(pushAdminService.pageTemplates(query));
    }

    @PutMapping("/templates")
    @Operation(summary = "保存推送模板")
    public Boolean saveTemplate(@Valid @RequestBody PushAdminRequest.SaveTemplate request) {
        return pushAdminService.saveTemplate(pushAdminConvert.toPo(request));
    }

    @PutMapping("/templates/status")
    @Operation(summary = "变更推送模板状态")
    public Boolean changeTemplateStatus(@Valid @RequestBody PushAdminRequest.TemplateStatus request) {
        return pushAdminService.changeTemplateStatus(request);
    }

    @DeleteMapping("/templates/{id}")
    @Operation(summary = "删除推送模板")
    public Boolean deleteTemplate(@PathVariable @NotNull Long id) {
        return pushAdminService.deleteTemplate(id);
    }

    @PostMapping("/templates/batch-delete")
    @Operation(summary = "批量删除推送模板")
    public Boolean batchDeleteTemplates(@Valid @RequestBody PushAdminRequest.BatchDelete request) {
        return pushAdminService.deleteTemplates(request.ids());
    }

    @PostMapping("/preferences/page")
    @Operation(summary = "推送偏好分页")
    public Page<PushAdminVo.Preference> pagePreferences(@Valid @RequestBody PushQuery query) {
        return pushAdminConvert.toPreferencePage(pushAdminService.pagePreferences(query));
    }

    @PutMapping("/preferences")
    @Operation(summary = "保存推送偏好")
    public Boolean savePreference(@Valid @RequestBody PushAdminRequest.SavePreference request) {
        return pushAdminService.savePreference(pushAdminConvert.toPo(request));
    }

    @DeleteMapping("/preferences/{id}")
    @Operation(summary = "删除推送偏好")
    public Boolean deletePreference(@PathVariable @NotNull Long id) {
        return pushAdminService.deletePreference(id);
    }

    @PostMapping("/preferences/batch-delete")
    @Operation(summary = "批量删除推送偏好")
    public Boolean batchDeletePreferences(@Valid @RequestBody PushAdminRequest.BatchDelete request) {
        return pushAdminService.deletePreferences(request.ids());
    }
}
