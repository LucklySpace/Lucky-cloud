package com.xy.lucky.system.function.notice.controller;

import com.xy.lucky.system.framework.auth.RequirePermission;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.framework.common.dto.AdminStatusRequest;
import com.xy.lucky.system.function.notice.convert.NoticeAdminConvert;
import com.xy.lucky.system.function.notice.dto.NoticeAdminRequest;
import com.xy.lucky.system.function.notice.dto.NoticeAdminVo;
import com.xy.lucky.system.function.notice.dto.NoticeQuery;
import com.xy.lucky.system.function.notice.service.ImNoticeAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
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
@RequestMapping("/api/{version}/im-admin/notices")
@Tag(name = "ImNoticeAdmin", description = "系统通知、站内信和送达回执后台管理")
@RequirePermission("im:notice")
public class ImNoticeAdminController {

    private final ImNoticeAdminService noticeAdminService;
    private final NoticeAdminConvert noticeAdminConvert;

    @PostMapping("/page")
    @Operation(summary = "分页查询系统通知")
    public Page<NoticeAdminVo.Notice> pageNotices(@Valid @RequestBody NoticeQuery query) {
        log.debug("分页查询系统通知: event=system.notice action=list status=received pageNum={} pageSize={}", query.pageNum(), query.pageSize());
        return noticeAdminConvert.toNoticePage(noticeAdminService.pageNotices(query));
    }

    @PutMapping
    @Operation(summary = "创建或更新系统通知")
    public Boolean saveNotice(@Valid @RequestBody NoticeAdminRequest.SaveNotice request) {
        log.info("创建或更新系统通知: event=system.notice action=save status=received noticeId={} noticeStatus={}", request.noticeId(), request.noticeStatus());
        return noticeAdminService.saveNotice(noticeAdminConvert.toPo(request));
    }

    @PutMapping("/status")
    @Operation(summary = "发布、下线或关闭系统通知")
    public Boolean updateNoticeStatus(@Valid @RequestBody AdminStatusRequest request) {
        log.info("发布、下线或关闭系统通知: event=system.notice action=update-status status=received noticeId={} noticeStatus={}", request.id(), request.status());
        return noticeAdminService.updateNoticeStatus(request);
    }

    @DeleteMapping("/{noticeId}")
    @Operation(summary = "删除系统通知")
    public Boolean deleteNotice(@PathVariable @NotNull Long noticeId) {
        log.info("删除系统通知: event=system.notice action=delete status=received noticeId={}", noticeId);
        return noticeAdminService.deleteNotice(noticeId);
    }

    @PostMapping("/batch-delete")
    @Operation(summary = "批量删除系统通知")
    public Boolean batchDeleteNotices(@Valid @RequestBody NoticeAdminRequest.BatchDelete request) {
        log.info("批量删除系统通知: event=system.notice action=delete status=received count={}", request.ids() == null ? 0 : request.ids().size());
        return noticeAdminService.deleteNotices(request.ids());
    }

    @PostMapping("/receipts/page")
    @Operation(summary = "分页查询系统通知用户回执")
    public Page<NoticeAdminVo.Receipt> pageNoticeReceipts(@Valid @RequestBody NoticeQuery query) {
        log.debug("分页查询系统通知用户回执: event=system.notice action=list-receipt status=received pageNum={} pageSize={}", query.pageNum(), query.pageSize());
        return noticeAdminConvert.toReceiptPage(noticeAdminService.pageNoticeReceipts(query));
    }

    @PostMapping("/receipts/batch-delete")
    @Operation(summary = "批量删除系统通知回执")
    public Boolean batchDeleteNoticeReceipts(@Valid @RequestBody NoticeAdminRequest.BatchDelete request) {
        log.info("批量删除系统通知回执: event=system.notice action=delete-receipt status=received count={}", request.ids() == null ? 0 : request.ids().size());
        return noticeAdminService.deleteNoticeReceipts(request.ids());
    }

    @PostMapping("/system-messages/page")
    @Operation(summary = "分页查询系统消息")
    public Page<NoticeAdminVo.SystemMessage> pageSystemMessages(@Valid @RequestBody NoticeQuery query) {
        log.debug("分页查询系统消息: event=system.notice action=list-system-message status=received pageNum={} pageSize={}", query.pageNum(), query.pageSize());
        return noticeAdminConvert.toSystemMessagePage(noticeAdminService.pageSystemMessages(query));
    }

    @PutMapping("/system-messages")
    @Operation(summary = "新增或更新系统消息")
    public Boolean saveSystemMessage(@Valid @RequestBody NoticeAdminRequest.SaveSystemMessage request) {
        log.info("新增或更新系统消息: event=system.notice action=save-system-message status=received messageId={}", request.messageId());
        return noticeAdminService.saveSystemMessage(noticeAdminConvert.toPo(request));
    }

    @DeleteMapping("/system-messages/{messageId}")
    @Operation(summary = "删除系统消息")
    public Boolean deleteSystemMessage(@PathVariable @NotNull Long messageId) {
        log.info("删除系统消息: event=system.notice action=delete-system-message status=received messageId={}", messageId);
        return noticeAdminService.deleteSystemMessage(messageId);
    }

    @PostMapping("/system-messages/batch-delete")
    @Operation(summary = "批量删除系统消息")
    public Boolean batchDeleteSystemMessages(@Valid @RequestBody NoticeAdminRequest.BatchDelete request) {
        log.info("批量删除系统消息: event=system.notice action=delete-system-message status=received count={}", request.ids() == null ? 0 : request.ids().size());
        return noticeAdminService.deleteSystemMessages(request.ids());
    }
}
