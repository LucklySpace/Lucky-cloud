package com.xy.lucky.database.web.controller;

import com.xy.lucky.database.web.security.SecurityInner;
import com.xy.lucky.database.web.service.ImSessionService;
import com.xy.lucky.domain.po.ImSessionPo;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.extern.slf4j.Slf4j;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.List;

@Slf4j
@SecurityInner
@RestController
@RequestMapping("/api/{version}/database/session")
@Tag(name = "ImSession", description = "会话数据库接口")
@Validated
public class ImSessionController {

    @Resource
    private ImSessionService imSessionService;

    @GetMapping("/selectOne")
    @Operation(summary = "根据会话ID获取会话", description = "按 sessionId 查询会话记录")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "成功",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ImSessionPo.class)))
    })
    public Mono<ImSessionPo> getSession(@RequestParam("sessionId") @NotNull @Positive Long sessionId) {
        log.debug("查询会话: event=database.session action=get status=received sessionId={}", sessionId);
        return Mono.fromCallable(() -> imSessionService.queryOne(sessionId)).subscribeOn(Schedulers.boundedElastic());
    }

    @PostMapping("/selectListByIds")
    @Operation(summary = "批量获取会话", description = "按 sessionId 列表批量查询会话记录")
    public Mono<List<ImSessionPo>> listByIds(@RequestBody @NotEmpty List<@NotNull @Positive Long> sessionIds) {
        log.debug("批量查询会话: event=database.session action=listByIds status=received count={}", sessionIds.size());
        return Mono.fromCallable(() -> imSessionService.queryListByIds(sessionIds)).subscribeOn(Schedulers.boundedElastic());
    }

    @PostMapping("/insert")
    @Operation(summary = "创建会话", description = "新增会话记录")
    public Mono<Boolean> create(@RequestBody @Valid ImSessionPo sessionPo) {
        log.info("创建会话: event=database.session action=create status=received sessionId={}", sessionPo.getSessionId());
        return Mono.fromCallable(() -> imSessionService.create(sessionPo)).subscribeOn(Schedulers.boundedElastic());
    }

    @PostMapping("/batchInsert")
    @Operation(summary = "批量创建会话", description = "批量新增会话记录")
    public Mono<Boolean> createBatch(@RequestBody @NotEmpty List<@Valid ImSessionPo> sessionPoList) {
        log.info("批量创建会话: event=database.session action=createBatch status=received count={}", sessionPoList.size());
        return Mono.fromCallable(() -> imSessionService.createBatch(sessionPoList)).subscribeOn(Schedulers.boundedElastic());
    }

    @PutMapping("/update")
    @Operation(summary = "更新会话", description = "根据 sessionId 更新会话记录")
    public Mono<Boolean> update(@RequestBody @Valid ImSessionPo sessionPo) {
        log.info("更新会话: event=database.session action=update status=received sessionId={}", sessionPo.getSessionId());
        return Mono.fromCallable(() -> imSessionService.modify(sessionPo)).subscribeOn(Schedulers.boundedElastic());
    }

    @DeleteMapping("/deleteById")
    @Operation(summary = "删除会话", description = "根据 sessionId 删除会话记录")
    public Mono<Boolean> delete(@RequestParam("sessionId") @NotNull @Positive Long sessionId) {
        log.info("删除会话: event=database.session action=delete status=received sessionId={}", sessionId);
        return Mono.fromCallable(() -> imSessionService.removeOne(sessionId)).subscribeOn(Schedulers.boundedElastic());
    }
}

