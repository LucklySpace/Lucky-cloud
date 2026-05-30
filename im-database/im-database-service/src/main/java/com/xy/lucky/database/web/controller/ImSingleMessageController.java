package com.xy.lucky.database.web.controller;


import com.xy.lucky.database.web.security.SecurityInner;
import com.xy.lucky.database.web.service.ImSingleMessageService;
import com.xy.lucky.domain.po.ImMessagePo;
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
@RequestMapping("/api/{version}/database/single/message")
@Tag(name = "ImPrivate", description = "私聊消息数据库接口")
@Validated
public class ImSingleMessageController {

    @Resource
    private ImSingleMessageService imSingleMessageService;

    /**
     * 根据id查询私聊消息
     *
     * @param messageId 私聊消息id
     * @return 私聊消息
     */
    @GetMapping("/selectOne")
    @Operation(summary = "根据ID获取私聊消息", description = "返回指定消息ID的单聊消息")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "成功",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ImMessagePo.class))),
            @ApiResponse(responseCode = "404", description = "未找到")
    })
    public Mono<ImMessagePo> getSingleMessageById(@RequestParam("messageId") @NotNull @Positive Long messageId) {
        return Mono.fromCallable(() -> imSingleMessageService.queryOne(messageId)).subscribeOn(Schedulers.boundedElastic());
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
    @Operation(summary = "获取会话消息列表", description = "按会话ID与序列获取消息列表")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "成功",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ImMessagePo.class)))
    })
    public Mono<List<ImMessagePo>> listSingleMessages(@RequestParam("sessionId") @NotNull @Positive Long sessionId,
                                                      @RequestParam(value = "minSequence", required = false) @PositiveOrZero Long minSequence,
                                                      @RequestParam(value = "limit", required = false) @Positive @Max(1000) Integer limit) {
        return Mono.fromCallable(() -> imSingleMessageService.queryList(sessionId, minSequence, limit)).subscribeOn(Schedulers.boundedElastic());
    }

    /**
    /**
     * 插入私聊消息
     *
     * @param messagePo 私聊消息
     */
    @PostMapping("/insert")
    @Operation(summary = "创建单聊消息", description = "新增单聊消息")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "创建成功")
    })
    public Mono<Boolean> createSingleMessage(@RequestBody @Valid ImMessagePo messagePo) {
        return Mono.fromCallable(() -> imSingleMessageService.create(messagePo)).subscribeOn(Schedulers.boundedElastic());
    }


    /**
     * 删除私聊消息
     *
     * @param messageId 私聊消息id
     */
    @DeleteMapping("/deleteById")
    @Operation(summary = "删除单聊消息", description = "根据ID删除单聊消息")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "删除成功"),
            @ApiResponse(responseCode = "404", description = "未找到")
    })
    public Mono<Boolean> deleteSingleMessageById(@RequestParam("messageId") @NotNull @Positive Long messageId) {
        return Mono.fromCallable(() -> imSingleMessageService.removeOne(messageId)).subscribeOn(Schedulers.boundedElastic());
    }
    
    /**
     * 批量插入私聊消息
     *
     * @param messagePoList 私聊消息列表
     */
    @PostMapping("/batchInsert")
    @Operation(summary = "批量创建单聊消息", description = "批量新增单聊消息")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "创建成功")
    })
    public Mono<Boolean> createSingleMessagesBatch(@RequestBody @NotEmpty List<@Valid ImMessagePo> messagePoList) {
        return Mono.fromCallable(() -> imSingleMessageService.createBatch(messagePoList)).subscribeOn(Schedulers.boundedElastic());
    }

    /**
     * 插入或更新私聊消息
     *
     * @param messagePo 私聊消息
     */
    @PostMapping("/saveOrUpdate")
    @Operation(summary = "新增或更新单聊消息", description = "存在则更新，不存在则新增")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "操作成功")
    })
    public Mono<Boolean> upsertSingleMessage(@RequestBody @Valid ImMessagePo messagePo) {
        return Mono.fromCallable(() -> imSingleMessageService.saveOrUpdate(messagePo)).subscribeOn(Schedulers.boundedElastic());
    }
    
    /**
     * 更新私聊消息
     *
     * @param messagePo 私聊消息
     */
    @PutMapping("/update")
    @Operation(summary = "更新单聊消息", description = "根据ID更新单聊消息")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "更新成功")
    })
    public Mono<Boolean> updateSingleMessage(@RequestBody @Valid ImMessagePo messagePo) {
        return Mono.fromCallable(() -> imSingleMessageService.modify(messagePo)).subscribeOn(Schedulers.boundedElastic());
    }

}
