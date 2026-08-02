package com.xy.lucky.system.function.message.controller;

import com.xy.lucky.system.framework.auth.RequirePermission;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.function.message.convert.MessageAdminConvert;
import com.xy.lucky.system.function.message.dto.MessageAdminRequest;
import com.xy.lucky.system.function.message.dto.MessageAdminVo;
import com.xy.lucky.system.function.message.dto.MessageAuditQuery;
import com.xy.lucky.system.function.message.dto.SessionQuery;
import com.xy.lucky.system.function.message.service.ImMessageAuditService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/{version}/im-admin/messages")
@Tag(name = "ImMessageAudit", description = "消息审计、会话和离线消息后台管理")
@RequirePermission("im:message")
public class ImMessageAuditController {

    private final ImMessageAuditService messageAuditService;
    private final MessageAdminConvert messageAdminConvert;

    @PostMapping("/private/page")
    @Operation(summary = "分页审计私聊消息")
    public Page<MessageAdminVo.PrivateMessage> pagePrivateMessages(@Valid @RequestBody MessageAuditQuery query) {
        log.debug("分页审计私聊消息: event=system.message action=list-private status=received pageNum={} pageSize={}", query.pageNum(), query.pageSize());
        return messageAdminConvert.toPrivatePage(messageAuditService.pagePrivateMessages(query));
    }

    @DeleteMapping("/private/{messageId}")
    @Operation(summary = "删除私聊消息")
    public Boolean deletePrivateMessage(@PathVariable @NotNull @Positive Long messageId) {
        log.info("删除私聊消息: event=system.message action=delete-private status=received messageId={}", messageId);
        return messageAuditService.deletePrivateMessage(messageId);
    }

    @PostMapping("/private/batch-delete")
    @Operation(summary = "批量删除私聊消息")
    public Boolean batchDeletePrivateMessages(@Valid @RequestBody MessageAdminRequest.BatchDelete request) {
        log.info("批量删除私聊消息: event=system.message action=delete-private status=received count={}", request.ids() == null ? 0 : request.ids().size());
        return messageAuditService.deletePrivateMessages(request.ids());
    }

    @PostMapping("/group/page")
    @Operation(summary = "分页审计群聊消息")
    public Page<MessageAdminVo.GroupMessage> pageGroupMessages(@Valid @RequestBody MessageAuditQuery query) {
        log.debug("分页审计群聊消息: event=system.message action=list-group status=received pageNum={} pageSize={}", query.pageNum(), query.pageSize());
        return messageAdminConvert.toGroupPage(messageAuditService.pageGroupMessages(query));
    }

    @DeleteMapping("/group/{messageId}")
    @Operation(summary = "删除群聊消息")
    public Boolean deleteGroupMessage(@PathVariable @NotNull @Positive Long messageId) {
        log.info("删除群聊消息: event=system.message action=delete-group status=received messageId={}", messageId);
        return messageAuditService.deleteGroupMessage(messageId);
    }

    @PostMapping("/group/batch-delete")
    @Operation(summary = "批量删除群聊消息")
    public Boolean batchDeleteGroupMessages(@Valid @RequestBody MessageAdminRequest.BatchDelete request) {
        log.info("批量删除群聊消息: event=system.message action=delete-group status=received count={}", request.ids() == null ? 0 : request.ids().size());
        return messageAuditService.deleteGroupMessages(request.ids());
    }

    @PostMapping("/sessions/page")
    @Operation(summary = "分页查询会话")
    public Page<MessageAdminVo.Session> pageSessions(@Valid @RequestBody SessionQuery query) {
        log.debug("分页查询会话: event=system.message action=list-session status=received pageNum={} pageSize={}", query.pageNum(), query.pageSize());
        return messageAdminConvert.toSessionPage(messageAuditService.pageSessions(query));
    }

    @DeleteMapping("/sessions/{sessionId}")
    @Operation(summary = "删除会话")
    public Boolean deleteSession(@PathVariable @NotNull @Positive Long sessionId) {
        log.info("删除会话: event=system.message action=delete-session status=received sessionId={}", sessionId);
        return messageAuditService.deleteSession(sessionId);
    }

    @PostMapping("/sessions/batch-delete")
    @Operation(summary = "批量删除会话")
    public Boolean batchDeleteSessions(@Valid @RequestBody MessageAdminRequest.BatchDelete request) {
        log.info("批量删除会话: event=system.message action=delete-session status=received count={}", request.ids() == null ? 0 : request.ids().size());
        return messageAuditService.deleteSessions(request.ids());
    }

    @PostMapping("/offline/page")
    @Operation(summary = "分页查询离线消息")
    public Page<MessageAdminVo.OfflineMessage> pageOfflineMessages(@Valid @RequestBody MessageAuditQuery query) {
        log.debug("分页查询离线消息: event=system.message action=list-offline status=received pageNum={} pageSize={}", query.pageNum(), query.pageSize());
        return messageAdminConvert.toOfflinePage(messageAuditService.pageOfflineMessages(query));
    }

    @DeleteMapping("/offline/{id}")
    @Operation(summary = "删除离线消息")
    public Boolean deleteOfflineMessage(@PathVariable @NotNull @Positive Long id) {
        log.info("删除离线消息: event=system.message action=delete-offline status=received id={}", id);
        return messageAuditService.deleteOfflineMessage(id);
    }

    @PostMapping("/offline/batch-delete")
    @Operation(summary = "批量删除离线消息")
    public Boolean batchDeleteOfflineMessages(@Valid @RequestBody MessageAdminRequest.BatchDelete request) {
        log.info("批量删除离线消息: event=system.message action=delete-offline status=received count={}", request.ids() == null ? 0 : request.ids().size());
        return messageAuditService.deleteOfflineMessages(request.ids());
    }

    @PostMapping("/outbox/page")
    @Operation(summary = "分页查询消息出站事件")
    public Page<MessageAdminVo.Outbox> pageOutbox(@Valid @RequestBody MessageAuditQuery query) {
        log.debug("分页查询消息出站事件: event=system.message action=list-outbox status=received pageNum={} pageSize={}", query.pageNum(), query.pageSize());
        return messageAdminConvert.toOutboxPage(messageAuditService.pageOutbox(query));
    }

    @DeleteMapping("/outbox/{id}")
    @Operation(summary = "删除消息出站事件")
    public Boolean deleteOutbox(@PathVariable @NotNull @Positive Long id) {
        log.info("删除消息出站事件: event=system.message action=delete-outbox status=received id={}", id);
        return messageAuditService.deleteOutbox(id);
    }

    @PostMapping("/outbox/batch-delete")
    @Operation(summary = "批量删除消息出站事件")
    public Boolean batchDeleteOutbox(@Valid @RequestBody MessageAdminRequest.BatchDelete request) {
        log.info("批量删除消息出站事件: event=system.message action=delete-outbox status=received count={}", request.ids() == null ? 0 : request.ids().size());
        return messageAuditService.deleteOutbox(request.ids());
    }
}
