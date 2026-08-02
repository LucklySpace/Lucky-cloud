package com.xy.lucky.database.web.controller;

import com.xy.lucky.database.web.security.SecurityInner;
import com.xy.lucky.database.web.service.ImGroupMessageService;
import com.xy.lucky.domain.po.ImGroupMessagePo;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.List;

@Slf4j
@SecurityInner
@RestController
@RequestMapping("/api/{version}/database/group/message")
@Tag(name = "ImGroup", description = "群聊消息数据库接口")
@Validated
public class ImGroupMessageController {

    @Resource
    private ImGroupMessageService imGroupMessageService;

    /**
     * 获取群聊消息
     *
     * @param messageId 消息id
     * @return 群聊消息
     */
    @GetMapping("/selectOne")
    @Operation(summary = "根据ID获取群聊消息", description = "返回指定消息ID的群聊消息")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "成功",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ImGroupMessagePo.class))),
            @ApiResponse(responseCode = "404", description = "未找到")
    })
    public Mono<ImGroupMessagePo> getGroupMessageById(@RequestParam("messageId") @NotNull @Positive Long messageId) {
        log.debug("查询群聊消息: event=database.group.message action=get status=received messageId={}", messageId);
        return Mono.fromCallable(() -> imGroupMessageService.queryOne(messageId)).subscribeOn(Schedulers.boundedElastic());
    }

    /**
     * 获取用户群聊消息
     *
     * @param sessionId   会话ID
     * @param minSequence 最小消息序列
     * @param limit       限制条数
     * @return 用户私聊消息
     */
    @GetMapping("/selectList")
    @Operation(summary = "获取会话消息列表", description = "按会话ID与序列获取消息列表")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "成功",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ImGroupMessagePo.class)))
    })
    public Mono<List<ImGroupMessagePo>> listGroupMessages(@RequestParam("sessionId") @NotNull @Positive Long sessionId,
                                                     @RequestParam(value = "minSequence", required = false) @PositiveOrZero Long minSequence,
                                                     @RequestParam(value = "limit", required = false) @Positive @Max(1000) Integer limit) {
        log.debug("查询群聊消息列表: event=database.group.message action=list status=received sessionId={} minSequence={} limit={}", sessionId, minSequence, limit);
        return Mono.fromCallable(() -> imGroupMessageService.queryList(sessionId, minSequence, limit)).subscribeOn(Schedulers.boundedElastic());
    }

    /**
     * 插入群聊消息
     *
     * @param messagePo 群聊消息
     */
    @PostMapping("/insert")
    @Operation(summary = "创建群聊消息", description = "新增群聊消息")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "创建成功")
    })
    public Mono<Boolean> createGroupMessage(@RequestBody @Valid ImGroupMessagePo messagePo) {
        log.info("创建群聊消息: event=database.group.message action=create status=received messageId={}", messagePo.getMessageId());
        return Mono.fromCallable(() -> imGroupMessageService.create(messagePo)).subscribeOn(Schedulers.boundedElastic());
    }

    /**
     * 批量插入群聊消息
     *
     * @param messagePoList 群聊消息列表
     */
    @PostMapping("/batchInsert")
    @Operation(summary = "批量创建群聊消息", description = "批量新增消息")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "创建成功")
    })
    public Mono<Boolean> createGroupMessageBatch(@RequestBody @NotEmpty List<@Valid ImGroupMessagePo> messagePoList) {
        log.info("批量创建群聊消息: event=database.group.message action=createBatch status=received count={}", messagePoList.size());
        return Mono.fromCallable(() -> imGroupMessageService.createBatch(messagePoList)).subscribeOn(Schedulers.boundedElastic());
    }

    /**
     * 更新群聊消息
     *
     * @param messagePo 群聊消息
     */
    @PutMapping("/update")
    @Operation(summary = "更新群聊消息", description = "根据ID更新群聊消息")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "更新成功")
    })
    public Mono<Boolean> updateGroupMessage(@RequestBody @Valid ImGroupMessagePo messagePo) {
        log.info("更新群聊消息: event=database.group.message action=update status=received messageId={}", messagePo.getMessageId());
        return Mono.fromCallable(() -> imGroupMessageService.modify(messagePo)).subscribeOn(Schedulers.boundedElastic());
    }

    /**
     * 删除群聊消息
     *
     * @param messageId 消息ID
     */
    @DeleteMapping("/deleteById")
    @Operation(summary = "删除群聊消息", description = "根据ID删除群聊消息")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "删除成功"),
            @ApiResponse(responseCode = "404", description = "未找到")
    })
    public Mono<Boolean> deleteGroupMessageById(@RequestParam("messageId") @NotNull @Positive Long messageId) {
        log.info("删除群聊消息: event=database.group.message action=delete status=received messageId={}", messageId);
        return Mono.fromCallable(() -> imGroupMessageService.removeOne(messageId)).subscribeOn(Schedulers.boundedElastic());
    }
}
