package com.xy.lucky.system.function.analytics.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.framework.auth.RequirePermission;
import com.xy.lucky.system.function.analytics.dto.AnalyticsDailyVo;
import com.xy.lucky.system.function.analytics.dto.AnalyticsOverviewVo;
import com.xy.lucky.system.function.analytics.service.AnalyticsAdminService;
import com.xy.lucky.system.function.rbac.dto.PageQuery;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/{version}/im-admin/analytics")
@RequirePermission("im:analytics")
@Tag(name = "IM 后台 - 数据分析")
public class AnalyticsAdminController {
    private final AnalyticsAdminService analyticsAdminService;

    @Operation(summary = "查询数据分析概览")
    @GetMapping("/overview")
    public AnalyticsOverviewVo overview() {
        log.debug("查询数据分析概览: event=system.analytics action=overview status=received");
        return analyticsAdminService.overview();
    }

    @Operation(summary = "分页查询运营日报")
    @PostMapping("/daily/page")
    public Page<AnalyticsDailyVo> pageDaily(@Valid @RequestBody PageQuery query) {
        log.debug("分页查询运营日报: event=system.analytics action=list-daily status=received pageNum={} pageSize={}", query.pageNum(), query.pageSize());
        return analyticsAdminService.pageDaily(query);
    }
}
