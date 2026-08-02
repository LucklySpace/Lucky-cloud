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
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Slf4j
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
        log.debug("查询集群健康概览: event=system.monitor action=overview status=received");
        return monitorAdminService.overview();
    }

    @GetMapping("/services")
    @Operation(summary = "各服务及在线实例列表")
    public List<ServiceHealthVo> services() {
        log.debug("查询各服务及在线实例列表: event=system.monitor action=services status=received");
        return monitorAdminService.services();
    }

    @PostMapping("/instances/page")
    @Operation(summary = "分页查询服务实例（Nacos）")
    public Page<ServiceInstanceVo> pageInstances(@Valid @RequestBody ServiceInstancePageQuery query) {
        log.debug("分页查询服务实例: event=system.monitor action=list-instance status=received pageNum={} pageSize={}", query.pageNum(), query.pageSize());
        return monitorAdminService.pageInstances(query);
    }

    @PutMapping("/instances/enabled")
    @Operation(summary = "启用/摘除服务实例流量")
    public ServiceHealthVo setEnabled(@Valid @RequestBody ServiceInstanceEnabledRequest request) {
        log.info("启用/摘除服务实例流量: event=system.monitor action=set-enabled status=received service={} host={} enabled={}", request.service(), request.host(), request.enabled());
        monitorAdminService.setEnabled(request);
        return monitorAdminService.services().stream()
                .filter(service -> service.service().equals(request.service()))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("服务不存在: " + request.service()));
    }

    @DeleteMapping("/instances")
    @Operation(summary = "从注册中心注销服务实例")
    public boolean deregister(@Valid @RequestBody ServiceInstanceKeyRequest request) {
        log.info("从注册中心注销服务实例: event=system.monitor action=deregister status=received service={} host={}", request.service(), request.host());
        return monitorAdminService.deregister(request);
    }
}
