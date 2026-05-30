package com.xy.lucky.business.controller;

import com.xy.lucky.business.api.dto.chat.ChatCreateDto;
import com.xy.lucky.business.api.dto.chat.ChatListDto;
import com.xy.lucky.business.api.dto.chat.ChatOneDto;
import com.xy.lucky.business.api.dto.chat.ChatReadDto;
import com.xy.lucky.business.api.vo.chat.ChatSessionListVo;
import com.xy.lucky.business.api.vo.chat.ChatSessionVo;
import com.xy.lucky.business.api.mapper.ChatApiMapper;
import com.xy.lucky.business.domain.dto.validation.ValidationGroups;
import com.xy.lucky.business.service.ChatService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Parameters;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Scheduler;
import reactor.core.scheduler.Schedulers;

import java.util.concurrent.Executor;

/**
 * 会话控制器：协议层使用 API DTO，业务层仍使用领域 {@link com.xy.lucky.business.domain.dto.ChatDto}。
 */
@Slf4j
@Validated
@RestController
@RequestMapping({"/api/chat", "/api/{version}/chat"})
@Tag(name = "chat", description = "用户会话")
public class ChatController {

    @Resource
    private ChatService chatService;

    @Resource
    private ChatApiMapper chatApiMapper;

    @Resource
    @Qualifier("virtualThreadExecutor")
    private Executor virtualThreadExecutor;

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
    public Mono<ChatSessionListVo> list(
            @RequestBody @Validated(ValidationGroups.Query.class) ChatListDto request) {
        return Mono.fromCallable(() ->
                        chatApiMapper.toListResponse(chatService.list(chatApiMapper.toChatDto(request))))
                .subscribeOn(getScheduler());
    }

    @PostMapping("/read")
    @Operation(summary = "标记已读", description = "标记会话消息为已读")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "操作成功")
    })
    @Parameters({
            @Parameter(name = "body", description = "会话信息", required = true, in = ParameterIn.DEFAULT)
    })
    public Mono<Void> read(@RequestBody @Validated(ValidationGroups.Create.class) ChatReadDto request) {
        return Mono.fromRunnable(() -> chatService.read(chatApiMapper.toChatDto(request)))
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
    public Mono<ChatSessionVo> one(@Valid @ModelAttribute ChatOneDto request) {
        return Mono.fromCallable(() ->
                        chatApiMapper.toResponse(chatService.one(request.getOwnerId(), request.getSessionId())))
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
    public Mono<ChatSessionVo> create(
            @RequestBody @Validated(ValidationGroups.Create.class) ChatCreateDto request) {
        return Mono.fromCallable(() ->
                        chatApiMapper.toResponse(chatService.create(chatApiMapper.toChatDto(request))))
                .subscribeOn(getScheduler());
    }
}
