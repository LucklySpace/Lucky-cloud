package com.xy.lucky.message.controller;

import com.xy.lucky.general.response.domain.Result;
import com.xy.lucky.message.api.dto.MessageActionDto;
import com.xy.lucky.message.api.dto.MessageAckDto;
import com.xy.lucky.message.api.dto.MessageReplayDto;
import com.xy.lucky.message.api.dto.MessageHistoryQueryDto;
import com.xy.lucky.message.api.dto.SingleMessageSendDto;
import com.xy.lucky.message.api.dto.GroupMessageSendDto;
import com.xy.lucky.message.api.dto.VideoMessageSendDto;
import com.xy.lucky.message.api.validation.ValidationGroups;
import com.xy.lucky.message.api.vo.GroupMessageSendVo;
import com.xy.lucky.message.api.vo.MessageHistoryListVo;
import com.xy.lucky.message.api.vo.SingleMessageSendVo;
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
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 消息 HTTP 入口：入参为 API DTO，出参由 {@link MessageService} 组装为 API VO。
 */
@Slf4j
@Validated
@RestController
@RequestMapping({"/api/message", "/api/{version}/message"})
@Tag(name = "message", description = "消息")
@RequiredArgsConstructor
public class MessageController {

    private final MessageService messageService;

    @PostMapping("/single")
    @Operation(summary = "发送单聊消息", description = "发送私聊消息")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "发送成功",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = SingleMessageSendVo.class)))
    })
    @Parameters({
            @Parameter(name = "body", description = "消息内容", required = true, in = ParameterIn.DEFAULT)
    })
    public SingleMessageSendVo sendSingleMessage(@Valid @RequestBody SingleMessageSendDto request) {
        return messageService.sendSingleMessage(request.getMessage());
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
    public GroupMessageSendVo sendGroupMessage(@Valid @RequestBody GroupMessageSendDto request) {
        return messageService.sendGroupMessage(request.getMessage());
    }

    @PostMapping("/media/video")
    @Operation(summary = "发送视频消息", description = "发送视频通话请求")
    @Parameters({
            @Parameter(name = "body", description = "视频消息", required = true, in = ParameterIn.DEFAULT)
    })
    public Result<Void> sendVideoMessage(@Valid @RequestBody VideoMessageSendDto request) {
        messageService.sendVideoMessage(request.getMessage());
        return Result.success();
    }

    @PostMapping("/recall")
    @Operation(summary = "消息操作", description = "兼容撤回/编辑等消息操作请求")
    @Parameters({
            @Parameter(name = "body", description = "消息操作请求", required = true, in = ParameterIn.DEFAULT)
    })
    public Result<Void> recallMessage(@Valid @RequestBody MessageActionDto request) {
        messageService.recallMessage(request.getAction());
        return Result.success();
    }

    @PostMapping("/ack")
    @Operation(summary = "消息确认", description = "客户端确认消息送达")
    @Parameters({
            @Parameter(name = "body", description = "确认请求", required = true, in = ParameterIn.DEFAULT)
    })
    public Result<Void> acknowledge(@Valid @RequestBody MessageAckDto request) {
        messageService.acknowledge(
                request.getMessageId() != null ? String.valueOf(request.getMessageId()) : null,
                request.getUserId() != null ? String.valueOf(request.getUserId()) : null);
        return Result.success();
    }

    @PostMapping("/offline/replay")
    @Operation(summary = "离线补发", description = "触发用户离线消息补发")
    @Parameters({
            @Parameter(name = "body", description = "重放请求", required = true, in = ParameterIn.DEFAULT)
    })
    public Result<Void> replayOfflineMessages(@Valid @RequestBody MessageReplayDto request) {
        messageService.replayOfflineMessages(
                request.getUserId() != null ? String.valueOf(request.getUserId()) : null);
        return Result.success();
    }

    @PostMapping("/single/list")
    @Operation(summary = "拉取私聊消息列表", description = "根据序列号增量拉取私聊消息")
    @Parameters({
            @Parameter(name = "body", description = "查询条件", required = true, in = ParameterIn.DEFAULT)
    })
    public MessageHistoryListVo singleList(
            @RequestBody @Validated(ValidationGroups.Query.class) MessageHistoryQueryDto request) {
        return messageService.singleList(request);
    }

    @PostMapping("/group/list")
    @Operation(summary = "拉取群聊消息列表", description = "根据序列号增量拉取群聊消息")
    @Parameters({
            @Parameter(name = "body", description = "查询条件", required = true, in = ParameterIn.DEFAULT)
    })
    public MessageHistoryListVo groupList(
            @RequestBody @Validated(ValidationGroups.Query.class) MessageHistoryQueryDto request) {
        return messageService.groupList(request);
    }
}
