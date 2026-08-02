package com.xy.lucky.business.controller;

import com.xy.lucky.business.api.dto.chat.*;
import com.xy.lucky.business.api.validation.ValidationGroups;
import com.xy.lucky.business.api.vo.chat.ChatSessionListVo;
import com.xy.lucky.business.api.vo.chat.ChatSessionVo;
import com.xy.lucky.business.service.ChatService;
import com.xy.lucky.business.web.CurrentUserId;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Parameters;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Scheduler;
import reactor.core.scheduler.Schedulers;

import java.util.concurrent.Executor;

/**
 * 会话 HTTP 接口：薄控制器，业务在 {@link ChatService}。
 */
@Slf4j
@Validated
@RestController
@RequestMapping({"/api/chat", "/api/{version}/chat"})
@Tag(name = "chat", description = "用户会话")
@RequiredArgsConstructor
public class ChatController {

    private final ChatService chatService;

    @Qualifier("virtualThreadExecutor")
    private final Executor virtualThreadExecutor;

    private Scheduler getScheduler() {
        return Schedulers.fromExecutor(virtualThreadExecutor);
    }

    @PostMapping("/list")
    @Operation(summary = "查询会话列表", description = "查询用户的会话列表")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "查询成功",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ChatSessionListVo.class)))
    })
    @Parameters({
            @Parameter(name = "body", description = "查询条件", required = true, in = ParameterIn.DEFAULT)
    })
    public Mono<ChatSessionListVo> list(@CurrentUserId Long uid,
            @RequestBody @Validated(ValidationGroups.Query.class) ChatListDto request) {
        log.debug("查询会话列表: event=business.chat-session action=list status=received");
        request.setOwnerId(uid); // 只查本人会话列表
        return Mono.fromCallable(() -> chatService.list(request)).subscribeOn(getScheduler());
    }

    @PostMapping("/read")
    @Operation(summary = "标记已读", description = "标记会话消息为已读")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "操作成功")
    })
    @Parameters({
            @Parameter(name = "body", description = "会话信息", required = true, in = ParameterIn.DEFAULT)
    })
    public Mono<Void> read(@CurrentUserId Long uid, @RequestBody @Validated(ValidationGroups.Create.class) ChatReadDto request) {
        log.debug("标记会话已读: event=business.chat-session action=read status=received toId={} chatType={}", request.getToId(), request.getChatType());
        request.setOwnerId(uid); // 只能标记自己会话已读
        return Mono.fromRunnable(() -> chatService.read(request))
                .subscribeOn(getScheduler())
                .then();
    }

    @GetMapping("/one")
    @Operation(summary = "查询单个会话", description = "根据所有者ID和会话ID查询会话详情")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "查询成功",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ChatSessionVo.class)))
    })
    @Parameters({
            @Parameter(name = "ownerId", description = "所有者ID", required = true, in = ParameterIn.QUERY),
            @Parameter(name = "sessionId", description = "会话ID", required = true, in = ParameterIn.QUERY)
    })
    public Mono<ChatSessionVo> one(@CurrentUserId Long uid, @Valid @ModelAttribute ChatOneDto request) {
        log.debug("查询单个会话: event=business.chat-session action=query status=received sessionId={}", request.getSessionId());
        // ownerId 恒取可信身份（原 request.getOwnerId() 可传他人 → 越权看他人会话）
        return Mono.fromCallable(() -> chatService.one(uid, request.getSessionId()))
                .subscribeOn(getScheduler());
    }

    @PostMapping("/create")
    @Operation(summary = "创建会话", description = "创建单向会话")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "创建成功",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ChatSessionVo.class)))
    })
    @Parameters({
            @Parameter(name = "body", description = "会话信息", required = true, in = ParameterIn.DEFAULT)
    })
    public Mono<ChatSessionVo> create(@CurrentUserId Long uid,
            @RequestBody @Validated(ValidationGroups.Create.class) ChatCreateDto request) {
        log.info("创建会话: event=business.chat-session action=create status=received toId={} chatType={}", request.getToId(), request.getChatType());
        request.setOwnerId(uid); // 只能给自己创建会话
        return Mono.fromCallable(() -> chatService.create(request)).subscribeOn(getScheduler());
    }

    @PostMapping("/update")
    @Operation(summary = "更新会话设置", description = "更新会话置顶、免打扰等用户侧设置")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "更新成功",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ChatSessionVo.class)))
    })
    @Parameters({
            @Parameter(name = "body", description = "会话设置", required = true, in = ParameterIn.DEFAULT)
    })
    public Mono<ChatSessionVo> update(@CurrentUserId Long uid,
            @RequestBody @Validated(ValidationGroups.Update.class) ChatUpdateDto request) {
        log.info("更新会话设置: event=business.chat-session action=update status=received sessionId={}", request.getSessionId());
        request.setOwnerId(uid); // 只能改自己的会话设置
        return Mono.fromCallable(() -> chatService.updateSettings(request)).subscribeOn(getScheduler());
    }

    @PostMapping("/clear")
    @Operation(summary = "清空聊天记录", description = "清零未读并推进已读游标；不删除服务端消息存档")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "操作成功")
    })
    public Mono<Void> clear(@CurrentUserId Long uid,
            @RequestBody @Validated(ValidationGroups.Update.class) ChatClearDto request) {
        log.info("清空聊天记录: event=business.chat-session action=clear status=received sessionId={}", request.getSessionId());
        request.setOwnerId(uid); // 只能清自己的会话
        return Mono.fromRunnable(() -> chatService.clearHistory(request))
                .subscribeOn(getScheduler())
                .then();
    }
}
