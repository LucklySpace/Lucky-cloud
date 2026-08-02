package com.xy.lucky.database.web.controller;

import com.xy.lucky.database.web.security.SecurityInner;
import com.xy.lucky.database.web.service.ImSessionReadCursorService;
import com.xy.lucky.domain.po.ImSessionReadCursorPo;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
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
@RequestMapping("/api/{version}/database/session/read-cursor")
@Tag(name = "ImSessionReadCursor", description = "会话已读游标数据库接口")
@Validated
public class ImSessionReadCursorController {

    @Resource
    private ImSessionReadCursorService imSessionReadCursorService;

    @GetMapping("/selectOne")
    @Operation(summary = "根据主键获取已读游标", description = "按 id 查询已读游标")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "成功",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ImSessionReadCursorPo.class)))
    })
    public Mono<ImSessionReadCursorPo> getOne(@RequestParam("id") @NotNull @Positive Long id) {
        log.debug("查询已读游标: event=database.session.cursor action=get status=received id={}", id);
        return Mono.fromCallable(() -> imSessionReadCursorService.queryOne(id)).subscribeOn(Schedulers.boundedElastic());
    }

    @GetMapping("/selectOneByUserAndSession")
    @Operation(summary = "按用户与会话获取已读游标", description = "按 userId + sessionId 查询已读游标")
    public Mono<ImSessionReadCursorPo> getOneByUserAndSession(@RequestParam("userId") @NotNull @Positive Long userId,
                                                              @RequestParam("sessionId") @NotNull @Positive Long sessionId) {
        log.debug("按用户与会话查询已读游标: event=database.session.cursor action=getByUserSession status=received userId={} sessionId={}", userId, sessionId);
        return Mono.fromCallable(() -> imSessionReadCursorService.queryOneByUserAndSession(userId, sessionId)).subscribeOn(Schedulers.boundedElastic());
    }

    @GetMapping("/selectListByUserId")
    @Operation(summary = "按用户查询已读游标列表", description = "按 userId 查询用户全部会话已读游标")
    public Mono<List<ImSessionReadCursorPo>> listByUserId(@RequestParam("userId") @NotNull @Positive Long userId) {
        log.debug("查询用户已读游标列表: event=database.session.cursor action=listByUser status=received userId={}", userId);
        return Mono.fromCallable(() -> imSessionReadCursorService.queryListByUserId(userId)).subscribeOn(Schedulers.boundedElastic());
    }

    @PostMapping("/insert")
    @Operation(summary = "创建已读游标", description = "新增已读游标记录")
    public Mono<Boolean> create(@RequestBody @Valid ImSessionReadCursorPo cursorPo) {
        log.info("创建已读游标: event=database.session.cursor action=create status=received sessionId={}", cursorPo.getSessionId());
        return Mono.fromCallable(() -> imSessionReadCursorService.create(cursorPo)).subscribeOn(Schedulers.boundedElastic());
    }

    @PostMapping("/saveOrUpdate")
    @Operation(summary = "创建或更新已读游标", description = "按 userId + sessionId 进行幂等 upsert")
    public Mono<Boolean> createOrModify(@RequestBody @Valid ImSessionReadCursorPo cursorPo) {
        log.info("创建或更新已读游标: event=database.session.cursor action=upsert status=received sessionId={}", cursorPo.getSessionId());
        return Mono.fromCallable(() -> imSessionReadCursorService.createOrModify(cursorPo)).subscribeOn(Schedulers.boundedElastic());
    }

    @DeleteMapping("/deleteById")
    @Operation(summary = "删除已读游标", description = "按 id 删除已读游标记录")
    public Mono<Boolean> delete(@RequestParam("id") @NotNull @Positive Long id) {
        log.info("删除已读游标: event=database.session.cursor action=delete status=received id={}", id);
        return Mono.fromCallable(() -> imSessionReadCursorService.removeOne(id)).subscribeOn(Schedulers.boundedElastic());
    }
}

