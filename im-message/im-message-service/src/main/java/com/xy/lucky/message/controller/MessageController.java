package com.xy.lucky.message.controller;

import com.xy.lucky.core.constants.IMConstant;
import com.xy.lucky.general.response.domain.Result;
import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.message.api.dto.*;
import com.xy.lucky.message.api.validation.ValidationGroups;
import com.xy.lucky.message.api.vo.GroupMessageSendVo;
import com.xy.lucky.message.api.vo.MessageHistoryListVo;
import com.xy.lucky.message.api.vo.SingleMessageSendVo;
import com.xy.lucky.core.model.IMessage;
import com.xy.lucky.message.exception.MessageException;
import com.xy.lucky.message.service.MessageService;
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
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.util.StringUtils;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Scheduler;
import reactor.core.scheduler.Schedulers;

import java.util.concurrent.Executor;

/**
 * 消息 HTTP 入口：入参为 API DTO，出参由 {@link MessageService} 组装为 API VO。
 *
 * <p>本模块跑在 WebFlux/Netty 上，事件循环线程数固定（约等于核数）。而 {@link MessageService}
 * 全链路是阻塞的（Redis Lua、Dubbo→im-database、Kafka 发送），若控制器直接返回裸 VO，
 * 方法体会在事件循环线程上同步执行——单机吞吐被 loop 数硬顶死，且一次慢 Redis 会拖住该 loop
 * 上所有连接。故所有阻塞入口统一 {@code Mono.fromCallable(...).subscribeOn(虚拟线程调度器)}，
 * 把阻塞工作移出事件循环（与 im-business 同一范式）。</p>
 */
@Slf4j
@Validated
@RestController
@RequestMapping("/api/{version}/message")
@Tag(name = "message", description = "消息")
public class MessageController {

    private final MessageService messageService;

    /** 阻塞工作的承载调度器：虚拟线程池，一次构建复用（避免每请求新建 Scheduler 包装对象）。 */
    private final Scheduler blockingScheduler;

    public MessageController(MessageService messageService,
                             @Qualifier("virtualThreadExecutor") Executor blockingExecutor) {
        this.messageService = messageService;
        this.blockingScheduler = Schedulers.fromExecutor(blockingExecutor);
    }

    @PostMapping("/single")
    @Operation(summary = "发送单聊消息", description = "发送私聊消息")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "发送成功",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = SingleMessageSendVo.class)))
    })
    @Parameters({
            @Parameter(name = "body", description = "消息内容", required = true, in = ParameterIn.DEFAULT)
    })
    public Mono<SingleMessageSendVo> sendSingleMessage(@Valid @RequestBody SingleMessageSendDto request,
                                                       @RequestHeader(name = IMConstant.USER_ID_HEADER, required = false) String userId) {
        return Mono.fromCallable(() -> {
            assertTrustedSender(userId, request.getMessage(), "单聊消息发送人");
            return messageService.sendSingleMessage(request.getMessage());
        }).subscribeOn(blockingScheduler);
    }

    @PostMapping("/group")
    @Operation(summary = "发送群聊消息", description = "发送群组消息")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "发送成功",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = GroupMessageSendVo.class)))
    })
    @Parameters({
            @Parameter(name = "body", description = "消息内容", required = true, in = ParameterIn.DEFAULT)
    })
    public Mono<GroupMessageSendVo> sendGroupMessage(@Valid @RequestBody GroupMessageSendDto request,
                                                     @RequestHeader(name = IMConstant.USER_ID_HEADER, required = false) String userId) {
        return Mono.fromCallable(() -> {
            assertTrustedSender(userId, request.getMessage(), "群聊消息发送人");
            return messageService.sendGroupMessage(request.getMessage());
        }).subscribeOn(blockingScheduler);
    }

    // 呼叫信令(VIDEO_MESSAGE)已从消息模块下线：客户端经 WS 上行，connect 直投 im-live 权威状态机。

    @PostMapping("/recall")
    @Operation(summary = "消息操作", description = "兼容撤回/编辑等消息操作请求")
    @Parameters({
            @Parameter(name = "body", description = "消息操作请求", required = true, in = ParameterIn.DEFAULT)
    })
    public Mono<Result<Void>> recallMessage(@Valid @RequestBody MessageActionDto request,
                                            @RequestHeader(name = IMConstant.USER_ID_HEADER, required = false) String userId) {
        return Mono.fromCallable(() -> {
            assertTrustedSender(userId, request.getAction(), "消息操作者");
            messageService.recallMessage(request.getAction());
            return Result.<Void>success();
        }).subscribeOn(blockingScheduler);
    }

    @PostMapping("/ack")
    @Operation(summary = "消息确认", description = "客户端确认消息送达；确认人取自网关鉴权，不接受请求体传入")
    @Parameters({
            @Parameter(name = "body", description = "确认请求", required = true, in = ParameterIn.DEFAULT)
    })
    public Mono<Result<Void>> acknowledge(@Valid @RequestBody MessageAckDto request,
                                          @RequestHeader(name = IMConstant.USER_ID_HEADER, required = false) String userId) {
        return Mono.fromCallable(() -> {
            String authedUserId = requireAuthenticatedUserId(userId);
            String messageId = request.getMessageId() != null ? String.valueOf(request.getMessageId()) : null;
            // per-user ACK（现状不变，权威）
            messageService.acknowledge(messageId, authedUserId);
            // per-device ACK（P2）：带 deviceType 时从对应设备槽同步队列删除，让 per-device 队列自清；per-device 未开启无副作用
            if (StringUtils.hasText(request.getDeviceType())) {
                messageService.acknowledgeForDevice(messageId, authedUserId, request.getDeviceType());
            }
            return Result.<Void>success();
        }).subscribeOn(blockingScheduler);
    }

    @PostMapping("/offline/replay")
    @Operation(summary = "离线补发", description = "触发当前登录用户的离线消息补发；用户取自网关鉴权。带 deviceType 时额外触发 per-device 同步批「按槽推」")
    public Mono<Result<Void>> replayOfflineMessages(
            @RequestHeader(name = IMConstant.USER_ID_HEADER, required = false) String userId,
            @RequestParam(name = "deviceType", required = false) String deviceType) {
        return Mono.fromCallable(() -> {
            String authedUserId = requireAuthenticatedUserId(userId);
            // per-user 补投仍是权威主链路（现状不变）
            messageService.replayOfflineMessages(authedUserId);
            // P2 双写观察：带上本端设备类型时，额外按设备槽补投同步批（per-device 未开启时服务端天然无副作用，队列为空）
            if (StringUtils.hasText(deviceType)) {
                messageService.replayForDevice(authedUserId, deviceType);
            }
            return Result.<Void>success();
        }).subscribeOn(blockingScheduler);
    }

    @PostMapping("/single/list")
    @Operation(summary = "拉取私聊消息列表", description = "根据序列号增量拉取私聊消息")
    @Parameters({
            @Parameter(name = "body", description = "查询条件", required = true, in = ParameterIn.DEFAULT)
    })
    public Mono<MessageHistoryListVo> singleList(
            @RequestBody @Validated(ValidationGroups.Query.class) MessageHistoryQueryDto request) {
        return Mono.fromCallable(() -> messageService.singleList(request)).subscribeOn(blockingScheduler);
    }

    @PostMapping("/group/list")
    @Operation(summary = "拉取群聊消息列表", description = "根据序列号增量拉取群聊消息")
    @Parameters({
            @Parameter(name = "body", description = "查询条件", required = true, in = ParameterIn.DEFAULT)
    })
    public Mono<MessageHistoryListVo> groupList(
            @RequestBody @Validated(ValidationGroups.Query.class) MessageHistoryQueryDto request) {
        return Mono.fromCallable(() -> messageService.groupList(request)).subscribeOn(blockingScheduler);
    }

    /**
     * 取网关注入的可信用户 ID。
     *
     * <p>这两个接口都按用户维度改动离线消息状态（补发会 claim 并占用租约，ACK 会删除记录）。
     * 若身份取自请求体，任何持有合法令牌的调用方都能操作他人的离线队列。
     * 网关 {@code GatewayAuthFilter} 以 {@code headers.set} 写入该头，覆盖客户端伪造值，故可信任；
     * 头缺失意味着流量绕过了网关，此时宁可拒绝，也不退回请求体取值。</p>
     */
    private String requireAuthenticatedUserId(String userId) {
        if (!StringUtils.hasText(userId)) {
            throw new MessageException(ResultCode.AUTH_AUTHENTICATION_FAILED, "缺少可信用户身份，请求须经网关鉴权");
        }
        return userId;
    }

    /**
     * 对外 HTTP 入口在经过网关时必须保证请求体 fromId 与可信身份一致。
     *
     * <p>本地压测/直连 im-message 时可能不会带 {@code X-User-Id}，此时保持兼容不拦截；
     * 一旦经过网关并带有可信身份，则禁止调用方通过请求体伪造发送人。</p>
     */
    private void assertTrustedSender(String trustedUserId, IMessage message, String fieldName) {
        if (!StringUtils.hasText(trustedUserId) || message == null) {
            return;
        }
        String fromId = message.getFromId();
        if (!StringUtils.hasText(fromId) || !trustedUserId.equals(fromId)) {
            throw new MessageException(ResultCode.AUTH_AUTHENTICATION_FAILED,
                    fieldName + "与当前登录用户不一致");
        }
    }
}
