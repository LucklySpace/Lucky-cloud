package com.xy.lucky.system.function.sms.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.framework.auth.RequirePermission;
import com.xy.lucky.system.function.sms.domain.ImSmsSendLogPo;
import com.xy.lucky.system.function.sms.dto.SmsAdminVo;
import com.xy.lucky.system.function.sms.dto.SmsQuery;
import com.xy.lucky.system.function.sms.service.SmsAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;

/**
 * 短信管理后台：发送记录查询 + 统计看板（业务库 im-core，只读）。
 *
 * <p>渠道启停/凭证/路由链/限流参数在「IM 运行时配置」（im_config 的 sms.channels / sms.code）
 * 已可热管理，本页专注可观测（记录与统计）——两者互补，不重复承载配置。
 */
@Slf4j
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/{version}/im-admin/sms")
@Tag(name = "SmsAdmin", description = "短信发送记录与统计")
@RequirePermission("im:sms")
public class SmsAdminController {

    private final SmsAdminService smsAdminService;

    @PostMapping("/records/page")
    @Operation(summary = "发送记录分页", description = "支持按手机号(哈希匹配)/状态/渠道/时间等过滤")
    public Page<SmsAdminVo.Record> pageRecords(@Valid @RequestBody SmsQuery query) {
        log.debug("短信发送记录分页: event=system.sms action=list status=received pageNum={} channel={} status={}",
                query.pageNum(), query.channel(), query.status());
        Page<ImSmsSendLogPo> src = smsAdminService.pageRecords(query);
        Page<SmsAdminVo.Record> out = new Page<>(src.getCurrent(), src.getSize(), src.getTotal());
        out.setRecords(src.getRecords().stream().map(smsAdminService::toVo).toList());
        return out;
    }

    @GetMapping("/dashboard")
    @Operation(summary = "统计看板", description = "概览成功率 + 渠道分布 + 错误码 Top + 日趋势；时间区间默认近 7 天")
    public SmsAdminVo.Dashboard dashboard(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startTime,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endTime) {
        log.debug("短信统计看板: event=system.sms action=dashboard status=received startTime={} endTime={}", startTime, endTime);
        return smsAdminService.dashboard(startTime, endTime);
    }
}
