package com.xy.lucky.system.function.push.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.framework.auth.RequirePermission;
import com.xy.lucky.system.function.push.convert.PushAdminConvert;
import com.xy.lucky.system.function.push.dto.PushAdminRequest;
import com.xy.lucky.system.function.push.dto.PushAdminVo;
import com.xy.lucky.system.function.push.dto.PushQuery;
import com.xy.lucky.system.function.push.service.PushAdminService;
import com.xy.lucky.rpc.api.push.NotificationRpcService;
import com.xy.lucky.rpc.api.push.dto.NotificationSendCommand;
import com.xy.lucky.rpc.api.push.dto.NotificationSendResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboReference;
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
@RequestMapping("/api/{version}/im-admin/push")
@Tag(name = "PushAdmin", description = "离线推送后台管理")
@RequirePermission("im:push")
public class PushAdminController {
    private final PushAdminService pushAdminService;
    private final PushAdminConvert pushAdminConvert;

    @DubboReference(check = false, timeout = 3000, retries = 0)
    private NotificationRpcService notificationRpcService;

    @GetMapping("/overview")
    @Operation(summary = "推送概览")
    public PushAdminVo.Overview overview() {
        log.debug("查询推送概览: event=system.push action=overview status=received");
        return pushAdminService.overview();
    }

    @GetMapping("/providers")
    @Operation(summary = "推送通道配置摘要", description = "只返回启用状态和配置完整性，不返回密钥、Token、p8 或 service-account 内容")
    public List<PushAdminVo.Provider> providers() {
        log.debug("查询推送通道配置摘要: event=system.push action=list-provider status=received");
        return pushAdminService.listProviders();
    }

    @PostMapping("/devices/page")
    @Operation(summary = "推送设备分页")
    public Page<PushAdminVo.Device> pageDevices(@Valid @RequestBody PushQuery query) {
        log.debug("推送设备分页: event=system.push action=list-device status=received pageNum={} pageSize={}", query.pageNum(), query.pageSize());
        return pushAdminConvert.toDevicePage(pushAdminService.pageDevices(query));
    }

    @PutMapping("/devices/status")
    @Operation(summary = "变更推送设备状态")
    public Boolean changeDeviceStatus(@Valid @RequestBody PushAdminRequest.DeviceStatus request) {
        log.info("变更推送设备状态: event=system.push action=change-device-status status=received id={} deviceStatus={}", request.id(), request.status());
        return pushAdminService.changeDeviceStatus(request);
    }

    @PutMapping("/devices/invalidate")
    @Operation(summary = "标记推送设备失效")
    public Boolean invalidateDevice(@Valid @RequestBody PushAdminRequest.DeviceInvalidate request) {
        log.info("标记推送设备失效: event=system.push action=invalidate-device status=received id={}", request.id());
        return pushAdminService.invalidateDevice(request);
    }

    @DeleteMapping("/devices/{id}")
    @Operation(summary = "删除推送设备")
    public Boolean deleteDevice(@PathVariable @NotNull Long id) {
        log.info("删除推送设备: event=system.push action=delete-device status=received id={}", id);
        return pushAdminService.deleteDevice(id);
    }

    @PostMapping("/devices/batch-delete")
    @Operation(summary = "批量删除推送设备")
    public Boolean batchDeleteDevices(@Valid @RequestBody PushAdminRequest.BatchDelete request) {
        log.info("批量删除推送设备: event=system.push action=delete-device status=received count={}", request.ids() == null ? 0 : request.ids().size());
        return pushAdminService.deleteDevices(request.ids());
    }

    @PostMapping("/tasks/page")
    @Operation(summary = "推送任务分页")
    public Page<PushAdminVo.Task> pageTasks(@Valid @RequestBody PushQuery query) {
        log.debug("推送任务分页: event=system.push action=list-task status=received pageNum={} pageSize={}", query.pageNum(), query.pageSize());
        return pushAdminConvert.toTaskPage(pushAdminService.pageTasks(query));
    }

    @PutMapping("/tasks/retry")
    @Operation(summary = "重试推送任务")
    public Boolean retryTask(@Valid @RequestBody PushAdminRequest.TaskAction request) {
        log.info("重试推送任务: event=system.push action=retry-task status=received id={}", request.id());
        return pushAdminService.retryTask(request);
    }

    @PutMapping("/tasks/cancel")
    @Operation(summary = "取消推送任务")
    public Boolean cancelTask(@Valid @RequestBody PushAdminRequest.TaskAction request) {
        log.info("取消推送任务: event=system.push action=cancel-task status=received id={}", request.id());
        return pushAdminService.cancelTask(request);
    }

    @DeleteMapping("/tasks/{id}")
    @Operation(summary = "删除推送任务")
    public Boolean deleteTask(@PathVariable @NotNull Long id) {
        log.info("删除推送任务: event=system.push action=delete-task status=received id={}", id);
        return pushAdminService.deleteTask(id);
    }

    @PostMapping("/tasks/batch-delete")
    @Operation(summary = "批量删除推送任务")
    public Boolean batchDeleteTasks(@Valid @RequestBody PushAdminRequest.BatchDelete request) {
        log.info("批量删除推送任务: event=system.push action=delete-task status=received count={}", request.ids() == null ? 0 : request.ids().size());
        return pushAdminService.deleteTasks(request.ids());
    }

    @PostMapping("/attempts/page")
    @Operation(summary = "推送投递记录分页")
    public Page<PushAdminVo.Attempt> pageAttempts(@Valid @RequestBody PushQuery query) {
        log.debug("推送投递记录分页: event=system.push action=list-attempt status=received pageNum={} pageSize={}", query.pageNum(), query.pageSize());
        return pushAdminConvert.toAttemptPage(pushAdminService.pageAttempts(query));
    }

    @PostMapping("/attempts/batch-delete")
    @Operation(summary = "批量删除推送投递记录")
    public Boolean batchDeleteAttempts(@Valid @RequestBody PushAdminRequest.BatchDelete request) {
        log.info("批量删除推送投递记录: event=system.push action=delete-attempt status=received count={}", request.ids() == null ? 0 : request.ids().size());
        return pushAdminService.deleteAttempts(request.ids());
    }

    @PostMapping("/templates/page")
    @Operation(summary = "推送模板分页")
    public Page<PushAdminVo.Template> pageTemplates(@Valid @RequestBody PushQuery query) {
        log.debug("推送模板分页: event=system.push action=list-template status=received pageNum={} pageSize={}", query.pageNum(), query.pageSize());
        return pushAdminConvert.toTemplatePage(pushAdminService.pageTemplates(query));
    }

    @PutMapping("/templates")
    @Operation(summary = "保存推送模板")
    public Boolean saveTemplate(@Valid @RequestBody PushAdminRequest.SaveTemplate request) {
        log.info("保存推送模板: event=system.push action=save-template status=received id={} templateStatus={}", request.id(), request.status());
        return pushAdminService.saveTemplate(pushAdminConvert.toPo(request));
    }

    @PutMapping("/templates/status")
    @Operation(summary = "变更推送模板状态")
    public Boolean changeTemplateStatus(@Valid @RequestBody PushAdminRequest.TemplateStatus request) {
        log.info("变更推送模板状态: event=system.push action=change-template-status status=received id={} templateStatus={}", request.id(), request.status());
        return pushAdminService.changeTemplateStatus(request);
    }

    @DeleteMapping("/templates/{id}")
    @Operation(summary = "删除推送模板")
    public Boolean deleteTemplate(@PathVariable @NotNull Long id) {
        log.info("删除推送模板: event=system.push action=delete-template status=received id={}", id);
        return pushAdminService.deleteTemplate(id);
    }

    @PostMapping("/templates/batch-delete")
    @Operation(summary = "批量删除推送模板")
    public Boolean batchDeleteTemplates(@Valid @RequestBody PushAdminRequest.BatchDelete request) {
        log.info("批量删除推送模板: event=system.push action=delete-template status=received count={}", request.ids() == null ? 0 : request.ids().size());
        return pushAdminService.deleteTemplates(request.ids());
    }

    @PostMapping("/templates/import")
    @Operation(summary = "批量导入通知模板", description = "按唯一键(templateCode,channel,locale) upsert，非法行跳过并计入 failed")
    public PushAdminVo.TemplateImportResult importTemplates(@Valid @RequestBody PushAdminRequest.TemplateImport request) {
        log.info("批量导入通知模板: event=system.push action=import-template status=received count={}", request.items() == null ? 0 : request.items().size());
        return pushAdminService.importTemplates(request.items() == null ? List.of()
                : request.items().stream().map(pushAdminConvert::toPo).toList());
    }

    @PostMapping("/templates/preview")
    @Operation(summary = "模板渲染预览", description = "后台自行做 {key}/${key}/{{key}} 占位符替换，不经 im-push")
    public PushAdminVo.TemplateRender previewTemplate(@Valid @RequestBody PushAdminRequest.TemplatePreview request) {
        log.debug("模板渲染预览: event=system.push action=preview-template status=received templateCode={} channel={}", request.templateCode(), request.channel());
        return pushAdminService.previewTemplate(request);
    }

    @PostMapping("/templates/test-send")
    @Operation(summary = "测试发送", description = "经 Dubbo 调 im-push NotificationRpcService，im-push 不在时返回受理失败不抛异常")
    public PushAdminVo.TestSendResult testSendTemplate(@Valid @RequestBody PushAdminRequest.TemplateTestSend request) {
        log.info("模板测试发送: event=system.push action=test-send-template status=received templateCode={} channel={}", request.templateCode(), request.channel());
        NotificationSendCommand command = pushAdminService.buildTestSendCommand(request);
        try {
            NotificationSendResult result = notificationRpcService.send(command);
            if (result == null) {
                return new PushAdminVo.TestSendResult(false, false, "通知服务无响应");
            }
            return new PushAdminVo.TestSendResult(result.isAccepted(), result.isDuplicated(),
                    result.isAccepted() ? "已受理" : "未受理");
        } catch (Exception ex) {
            log.warn("模板测试发送失败: event=system.push action=test-send-template status=failed templateCode={} reason={}", request.templateCode(), ex.getMessage());
            return new PushAdminVo.TestSendResult(false, false, "通知服务不可用: " + ex.getMessage());
        }
    }

    @PostMapping("/preferences/page")
    @Operation(summary = "推送偏好分页")
    public Page<PushAdminVo.Preference> pagePreferences(@Valid @RequestBody PushQuery query) {
        log.debug("推送偏好分页: event=system.push action=list-preference status=received pageNum={} pageSize={}", query.pageNum(), query.pageSize());
        return pushAdminConvert.toPreferencePage(pushAdminService.pagePreferences(query));
    }

    @PutMapping("/preferences")
    @Operation(summary = "保存推送偏好")
    public Boolean savePreference(@Valid @RequestBody PushAdminRequest.SavePreference request) {
        log.info("保存推送偏好: event=system.push action=save-preference status=received id={}", request.id());
        return pushAdminService.savePreference(pushAdminConvert.toPo(request));
    }

    @DeleteMapping("/preferences/{id}")
    @Operation(summary = "删除推送偏好")
    public Boolean deletePreference(@PathVariable @NotNull Long id) {
        log.info("删除推送偏好: event=system.push action=delete-preference status=received id={}", id);
        return pushAdminService.deletePreference(id);
    }

    @PostMapping("/preferences/batch-delete")
    @Operation(summary = "批量删除推送偏好")
    public Boolean batchDeletePreferences(@Valid @RequestBody PushAdminRequest.BatchDelete request) {
        log.info("批量删除推送偏好: event=system.push action=delete-preference status=received count={}", request.ids() == null ? 0 : request.ids().size());
        return pushAdminService.deletePreferences(request.ids());
    }
}
