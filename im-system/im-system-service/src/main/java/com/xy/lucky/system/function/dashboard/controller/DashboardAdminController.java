package com.xy.lucky.system.function.dashboard.controller;

import com.xy.lucky.system.function.dashboard.dto.DashboardOverviewVo;
import com.xy.lucky.system.function.dashboard.service.DashboardAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 后台首页概览统计。无 {@link com.xy.lucky.system.framework.auth.RequirePermission}，
 * 仅要求登录（拦截器统一校验 JWT），任意后台用户均可查看首页指标。
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/{version}/im-admin/dashboard")
@Tag(name = "DashboardAdmin", description = "后台首页概览统计")
public class DashboardAdminController {

    private final DashboardAdminService dashboardAdminService;

    @GetMapping("/overview")
    @Operation(summary = "后台概览统计（各业务实体总量）")
    public DashboardOverviewVo overview() {
        log.debug("查询后台概览统计: event=system.dashboard action=overview status=received");
        return dashboardAdminService.overview();
    }
}
