package com.xy.lucky.system.function.monitor.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.framework.auth.RequirePermission;
import com.xy.lucky.system.function.monitor.dto.MonitorOverviewVo;
import com.xy.lucky.system.function.monitor.dto.ServiceInstanceEnabledRequest;
import com.xy.lucky.system.function.monitor.dto.ServiceInstanceKeyRequest;
import com.xy.lucky.system.function.monitor.dto.ServiceInstancePageQuery;
import com.xy.lucky.system.function.monitor.dto.ServiceInstanceVo;
import com.xy.lucky.system.function.monitor.dto.ServiceHealthVo;
import com.xy.lucky.system.function.monitor.service.MonitorAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/{version}/im-admin/monitor")
@Tag(name = "ImMonitorAdmin", description = "服务/长连接集群健康监控（Nacos）")
@RequirePermission("im:monitor")
public class MonitorAdminController {

    private final MonitorAdminService monitorAdminService;

    @GetMapping("/overview")
    @Operation(summary = "集群健康概览（服务数/实例数/长连接节点）")
    public MonitorOverviewVo overview() {
        return monitorAdminService.overview();
    }

    @GetMapping("/services")
    @Operation(summary = "各服务及在线实例列表")
    public List<ServiceHealthVo> services() {
        return monitorAdminService.services();
    }

    @PostMapping("/instances/page")
    @Operation(summary = "分页查询服务实例（Nacos）")
    public Page<ServiceInstanceVo> pageInstances(@Valid @RequestBody ServiceInstancePageQuery query) {
        return monitorAdminService.pageInstances(query);
    }

    @PutMapping("/instances/enabled")
    @Operation(summary = "启用/摘除服务实例流量")
    public ServiceHealthVo setEnabled(@Valid @RequestBody ServiceInstanceEnabledRequest request) {
        monitorAdminService.setEnabled(request);
        return monitorAdminService.services().stream()
                .filter(service -> service.service().equals(request.service()))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("服务不存在: " + request.service()));
    }

    @DeleteMapping("/instances")
    @Operation(summary = "从注册中心注销服务实例")
    public boolean deregister(@Valid @RequestBody ServiceInstanceKeyRequest request) {
        return monitorAdminService.deregister(request);
    }
}
