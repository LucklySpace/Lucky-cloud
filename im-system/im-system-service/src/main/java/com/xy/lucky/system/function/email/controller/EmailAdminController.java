package com.xy.lucky.system.function.email.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.framework.auth.RequirePermission;
import com.xy.lucky.system.function.email.domain.ImEmailSendLogPo;
import com.xy.lucky.system.function.email.dto.EmailAdminVo;
import com.xy.lucky.system.function.email.dto.EmailQuery;
import com.xy.lucky.system.function.email.service.EmailAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;

/**
 * 邮件管理后台：发送记录 / 统计看板 / SMTP 渠道配置（对齐主流邮件服务控制台）。
 *
 * <p>发送方是 im-push 统一通知中心 EMAIL 渠道；模板与测试发送复用「通知模板」（PushAdminController /templates/*，
 * channel=EMAIL）。渠道配置落 im_config {@code notify.email}，字段级覆盖 im-push yml，热生效。
 */
@Slf4j
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/{version}/im-admin/email")
@Tag(name = "EmailAdmin", description = "邮件发送记录、统计与渠道配置")
@RequirePermission("im:email")
public class EmailAdminController {

    private final EmailAdminService emailAdminService;

    @PostMapping("/records/page")
    @Operation(summary = "发送记录分页", description = "支持按邮箱(哈希匹配)/状态/模板/时间等过滤")
    public Page<EmailAdminVo.Record> pageRecords(@Valid @RequestBody EmailQuery query) {
        log.debug("邮件发送记录分页: event=system.email action=list status=received pageNum={} status={}",
                query.pageNum(), query.status());
        Page<ImEmailSendLogPo> src = emailAdminService.pageRecords(query);
        Page<EmailAdminVo.Record> out = new Page<>(src.getCurrent(), src.getSize(), src.getTotal());
        out.setRecords(src.getRecords().stream().map(emailAdminService::toVo).toList());
        return out;
    }

    @GetMapping("/dashboard")
    @Operation(summary = "统计看板", description = "概览成功率 + 模板分布 + 日趋势；时间区间默认近 7 天")
    public EmailAdminVo.Dashboard dashboard(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startTime,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endTime) {
        log.debug("邮件统计看板: event=system.email action=dashboard status=received");
        return emailAdminService.dashboard(startTime, endTime);
    }

    @GetMapping("/channel")
    @Operation(summary = "邮件渠道配置", description = "im_config notify.email（密码掩码）+ im-push 实时生效状态")
    public EmailAdminVo.ChannelView channel() {
        log.debug("邮件渠道配置查询: event=system.email action=get-channel status=received");
        return emailAdminService.channel();
    }

    @PutMapping("/channel")
    @Operation(summary = "保存邮件渠道配置", description = "密码留空/掩码=沿用已存值；落 im_config 并发布快照，im-push 30s 内生效")
    public EmailAdminVo.ChannelView saveChannel(@RequestBody EmailAdminVo.ChannelConfig config) {
        log.info("邮件渠道配置保存: event=system.email action=save-channel status=received");
        return emailAdminService.saveChannel(config);
    }
}
