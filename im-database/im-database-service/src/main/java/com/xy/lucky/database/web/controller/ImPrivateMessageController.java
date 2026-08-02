package com.xy.lucky.database.web.controller;

import com.xy.lucky.database.web.security.SecurityInner;
import com.xy.lucky.database.web.service.ImPrivateMessageService;
import com.xy.lucky.domain.po.ImPrivateMessagePo;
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
@RequestMapping("/api/{version}/database/private/message")
@Tag(name = "ImPrivate", description = "私聊消息数据库接口（独立表）")
@Validated
public class ImPrivateMessageController {

    @Resource
    private ImPrivateMessageService imPrivateMessageService;

    /**
     * 根据id查询私聊消息
     *
     * @param messageId 私聊消息id
     * @return 私聊消息
     */
    @GetMapping("/selectOne")
    @Operation(summary = "根据ID获取私聊消息", description = "返回指定消息ID的私聊消息（独立表）")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "成功",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ImPrivateMessagePo.class))),
            @ApiResponse(responseCode = "404", description = "未找到")
    })
    public Mono<ImPrivateMessagePo> getPrivateMessageById(@RequestParam("messageId") @NotNull @Positive Long messageId) {
        log.debug("查询私聊消息: event=database.private.message action=get status=received messageId={}", messageId);
        return Mono.fromCallable(() -> imPrivateMessageService.queryOne(messageId)).subscribeOn(Schedulers.boundedElastic());
    }

    /**
     * 获取用户私聊消息
     *
     * @param sessionId   会话ID
     * @param minSequence 最小消息序列
     * @param limit       限制条数
     * @return 用户私聊消息
     */
    @GetMapping("/selectList")
    @Operation(summary = "获取会话消息列表", description = "按会话ID与序列获取私聊消息列表（独立表）")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "成功",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ImPrivateMessagePo.class)))
    })
    public Mono<List<ImPrivateMessagePo>> listPrivateMessages(@RequestParam("sessionId") @NotNull @Positive Long sessionId,
                                                             @RequestParam(value = "minSequence", required = false) @PositiveOrZero Long minSequence,
                                                             @RequestParam(value = "limit", required = false) @Positive @Max(1000) Integer limit) {
        log.debug("查询私聊消息列表: event=database.private.message action=list status=received sessionId={} minSequence={} limit={}", sessionId, minSequence, limit);
        return Mono.fromCallable(() -> imPrivateMessageService.queryList(sessionId, minSequence, limit)).subscribeOn(Schedulers.boundedElastic());
    }

    /**
     * 插入私聊消息
     *
     * @param messagePo 私聊消息
     */
    @PostMapping("/insert")
    @Operation(summary = "创建私聊消息", description = "新增私聊消息（独立表）")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "创建成功")
    })
    public Mono<Boolean> createPrivateMessage(@RequestBody @Valid ImPrivateMessagePo messagePo) {
        log.info("创建私聊消息: event=database.private.message action=create status=received messageId={}", messagePo.getMessageId());
        return Mono.fromCallable(() -> imPrivateMessageService.create(messagePo)).subscribeOn(Schedulers.boundedElastic());
    }

    /**
     * 删除私聊消息
     *
     * @param messageId 私聊消息id
     */
    @DeleteMapping("/deleteById")
    @Operation(summary = "删除私聊消息", description = "根据ID删除私聊消息（独立表）")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "删除成功"),
            @ApiResponse(responseCode = "404", description = "未找到")
    })
    public Mono<Boolean> deletePrivateMessageById(@RequestParam("messageId") @NotNull @Positive Long messageId) {
        log.info("删除私聊消息: event=database.private.message action=delete status=received messageId={}", messageId);
        return Mono.fromCallable(() -> imPrivateMessageService.removeOne(messageId)).subscribeOn(Schedulers.boundedElastic());
    }

    /**
     * 批量插入私聊消息
     *
     * @param messagePoList 私聊消息列表
     */
    @PostMapping("/batchInsert")
    @Operation(summary = "批量创建私聊消息", description = "批量新增私聊消息（独立表）")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "创建成功")
    })
    public Mono<Boolean> createPrivateMessagesBatch(@RequestBody @NotEmpty List<@Valid ImPrivateMessagePo> messagePoList) {
        log.info("批量创建私聊消息: event=database.private.message action=createBatch status=received count={}", messagePoList.size());
        return Mono.fromCallable(() -> imPrivateMessageService.createBatch(messagePoList)).subscribeOn(Schedulers.boundedElastic());
    }

    /**
     * 插入或更新私聊消息
     *
     * @param messagePo 私聊消息
     */
    @PostMapping("/saveOrUpdate")
    @Operation(summary = "新增或更新私聊消息", description = "存在则更新，不存在则新增（独立表）")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "操作成功")
    })
    public Mono<Boolean> upsertPrivateMessage(@RequestBody @Valid ImPrivateMessagePo messagePo) {
        log.info("新增或更新私聊消息: event=database.private.message action=upsert status=received messageId={}", messagePo.getMessageId());
        return Mono.fromCallable(() -> imPrivateMessageService.saveOrUpdate(messagePo)).subscribeOn(Schedulers.boundedElastic());
    }

    /**
     * 更新私聊消息
     *
     * @param messagePo 私聊消息
     */
    @PutMapping("/update")
    @Operation(summary = "更新私聊消息", description = "根据ID更新私聊消息（独立表）")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "更新成功")
    })
    public Mono<Boolean> updatePrivateMessage(@RequestBody @Valid ImPrivateMessagePo messagePo) {
        log.info("更新私聊消息: event=database.private.message action=update status=received messageId={}", messagePo.getMessageId());
        return Mono.fromCallable(() -> imPrivateMessageService.modify(messagePo)).subscribeOn(Schedulers.boundedElastic());
    }
}
