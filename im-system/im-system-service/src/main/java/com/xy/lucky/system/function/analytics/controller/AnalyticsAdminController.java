package com.xy.lucky.system.function.analytics.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.framework.auth.RequirePermission;
import com.xy.lucky.system.function.analytics.dto.AnalyticsDailyVo;
import com.xy.lucky.system.function.analytics.dto.AnalyticsOverviewVo;
import com.xy.lucky.system.function.analytics.service.AnalyticsAdminService;
import com.xy.lucky.system.function.rbac.dto.PageQuery;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/{version}/im-admin/analytics")
@RequirePermission("im:analytics")
public class AnalyticsAdminController {
    private final AnalyticsAdminService analyticsAdminService;

    @GetMapping("/overview")
    public AnalyticsOverviewVo overview() {
        return analyticsAdminService.overview();
    }

    @PostMapping("/daily/page")
    public Page<AnalyticsDailyVo> pageDaily(@Valid @RequestBody PageQuery query) {
        return analyticsAdminService.pageDaily(query);
    }
}
