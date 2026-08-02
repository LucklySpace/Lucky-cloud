package com.xy.lucky.system.function.config.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.framework.auth.RequirePermission;
import com.xy.lucky.system.function.config.convert.SystemConfigConvert;
import com.xy.lucky.system.function.config.dto.SystemConfigQuery;
import com.xy.lucky.system.function.config.dto.SystemConfigRequest;
import com.xy.lucky.system.function.config.dto.SystemConfigVo;
import com.xy.lucky.system.function.config.service.SystemConfigService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.List;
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
@RequestMapping("/api/{version}/system/configs")
@Tag(name = "SystemConfig", description = "系统参数配置")
@RequirePermission("system:config")
public class SystemConfigController {

    private final SystemConfigService configService;
    private final SystemConfigConvert configConvert;

    @PostMapping("/page")
    @Operation(summary = "分页查询系统参数")
    public Page<SystemConfigVo.Config> page(@Valid @RequestBody SystemConfigQuery query) {
        log.debug("分页查询系统参数: event=system.config action=list status=received pageNum={} pageSize={}", query.pageNum(), query.pageSize());
        return configConvert.toPage(configService.page(query));
    }

    @GetMapping("/{id}")
    @Operation(summary = "查询系统参数详情")
    public SystemConfigVo.Config detail(@PathVariable @NotNull @Positive Long id) {
        log.debug("查询系统参数详情: event=system.config action=query status=received id={}", id);
        return configConvert.toVo(configService.detail(id));
    }

    @GetMapping("/key/{key}")
    @Operation(summary = "按参数键查询系统参数")
    public SystemConfigVo.Config getByKey(@PathVariable @NotBlank String key) {
        log.debug("按参数键查询系统参数: event=system.config action=query-by-key status=received configKey={}", key);
        return configConvert.toVo(configService.getByKey(key));
    }

    @PostMapping("/batch")
    @Operation(summary = "按参数键批量查询系统参数")
    public List<SystemConfigVo.Config> batch(@Valid @RequestBody SystemConfigRequest.Keys request) {
        log.debug("按参数键批量查询系统参数: event=system.config action=query-batch status=received count={}", request.keys() == null ? 0 : request.keys().size());
        return configService.listByKeys(request.keys()).stream().map(configConvert::toVo).toList();
    }

    @GetMapping("/categories")
    @Operation(summary = "查询系统参数分类")
    public List<String> categories() {
        log.debug("查询系统参数分类: event=system.config action=categories status=received");
        return configService.categories();
    }

    @PostMapping
    @Operation(summary = "创建系统参数")
    public SystemConfigVo.Config create(@Valid @RequestBody SystemConfigRequest.Save request) {
        log.info("创建系统参数: event=system.config action=create status=received configKey={} valueType={}", request.configKey(), request.valueType());
        return configConvert.toVo(configService.save(configConvert.toPo(request)));
    }

    @PutMapping
    @Operation(summary = "更新系统参数")
    public SystemConfigVo.Config update(@Valid @RequestBody SystemConfigRequest.Save request) {
        log.info("更新系统参数: event=system.config action=update status=received configKey={} valueType={}", request.configKey(), request.valueType());
        return configConvert.toVo(configService.save(configConvert.toPo(request)));
    }

    @PutMapping("/{id}/status")
    @Operation(summary = "启用或禁用系统参数")
    public SystemConfigVo.Config updateStatus(@PathVariable @NotNull @Positive Long id,
                                              @Valid @RequestBody SystemConfigRequest.Status request) {
        log.info("启用或禁用系统参数: event=system.config action=update-status status=received id={} configStatus={}", id, request.status());
        return configConvert.toVo(configService.updateStatus(id, request.status()));
    }

    @PostMapping("/{id}/restore-default")
    @Operation(summary = "恢复系统参数默认值")
    public SystemConfigVo.Config restoreDefault(@PathVariable @NotNull @Positive Long id) {
        log.info("恢复系统参数默认值: event=system.config action=restore-default status=received id={}", id);
        return configConvert.toVo(configService.restoreDefault(id));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "删除系统参数")
    public Boolean delete(@PathVariable @NotNull @Positive Long id) {
        log.info("删除系统参数: event=system.config action=delete status=received id={}", id);
        return configService.delete(id);
    }
}
