package com.xy.lucky.message.controller;

import com.xy.lucky.message.api.dto.*;
import com.xy.lucky.message.api.vo.GroupMessageSendVo;
import com.xy.lucky.message.api.vo.MessageHistoryListVo;
import com.xy.lucky.message.api.vo.SingleMessageSendVo;
import com.xy.lucky.message.api.mapper.MessageApiMapper;
import com.xy.lucky.message.domain.dto.validation.ValidationGroups;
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
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 消息控制器：入参统一为 API 请求 DTO，出参为 API 响应 DTO（发送类返回包装后的协议模型）。
 */
@Slf4j
@Validated
@RestController
@RequestMapping({"/api/message", "/api/{version}/message"})
@Tag(name = "message", description = "消息")
public class MessageController {

    @Resource
    private MessageService messageService;

    @Resource
    private MessageApiMapper messageApiMapper;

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
        return new SingleMessageSendVo(messageService.sendSingleMessage(request.getMessage()));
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
        return new GroupMessageSendVo(messageService.sendGroupMessage(request.getMessage()));
    }

    @PostMapping("/media/video")
    @Operation(summary = "发送视频消息", description = "发送视频通话请求")
    @Parameters({
            @Parameter(name = "body", description = "视频消息", required = true, in = ParameterIn.DEFAULT)
    })
    public void sendVideoMessage(@Valid @RequestBody VideoMessageSendDto request) {
        messageService.sendVideoMessage(request.getMessage());
    }

    @PostMapping("/recall")
    @Operation(summary = "消息操作", description = "兼容撤回/编辑等消息操作请求")
    @Parameters({
            @Parameter(name = "body", description = "消息操作请求", required = true, in = ParameterIn.DEFAULT)
    })
    public void recallMessage(@Valid @RequestBody MessageActionDto request) {
        messageService.recallMessage(request.getAction());
    }

    @PostMapping("/ack")
    @Operation(summary = "消息确认", description = "客户端确认消息送达")
    @Parameters({
            @Parameter(name = "body", description = "确认请求", required = true, in = ParameterIn.DEFAULT)
    })
    public void acknowledge(@Valid @RequestBody MessageAckApiDto request) {
        messageService.acknowledge(request.getMessageId(), request.getUserId());
    }

    @PostMapping("/offline/replay")
    @Operation(summary = "离线补发", description = "触发用户离线消息补发")
    @Parameters({
            @Parameter(name = "body", description = "重放请求", required = true, in = ParameterIn.DEFAULT)
    })
    public void replayOfflineMessages(@Valid @RequestBody MessageReplayApiDto request) {
        messageService.replayOfflineMessages(request.getUserId());
    }

    @PostMapping("/single/list")
    @Operation(summary = "拉取私聊消息列表", description = "根据序列号增量拉取私聊消息")
    @Parameters({
            @Parameter(name = "body", description = "查询条件", required = true, in = ParameterIn.DEFAULT)
    })
    public MessageHistoryListVo singleList(
            @RequestBody @Validated(ValidationGroups.Query.class) MessageHistoryQueryDto request) {
        return new MessageHistoryListVo(
                messageApiMapper.toMessageRecordList(messageService.singleList(messageApiMapper.toChatDto(request))));
    }

    @PostMapping("/group/list")
    @Operation(summary = "拉取群聊消息列表", description = "根据序列号增量拉取群聊消息")
    @Parameters({
            @Parameter(name = "body", description = "查询条件", required = true, in = ParameterIn.DEFAULT)
    })
    public MessageHistoryListVo groupList(
            @RequestBody @Validated(ValidationGroups.Query.class) MessageHistoryQueryDto request) {
        return new MessageHistoryListVo(
                messageApiMapper.toMessageRecordList(messageService.groupList(messageApiMapper.toChatDto(request))));
    }
}
