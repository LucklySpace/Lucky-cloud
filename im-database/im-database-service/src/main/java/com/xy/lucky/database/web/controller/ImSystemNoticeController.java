package com.xy.lucky.database.web.controller;

import com.xy.lucky.database.web.security.SecurityInner;
import com.xy.lucky.database.web.service.ImSystemNoticeService;
import com.xy.lucky.domain.po.ImSystemNoticePo;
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
@RequestMapping("/api/{version}/database/system/notice")
@Tag(name = "ImSystemNotice", description = "系统通知数据库接口")
@Validated
public class ImSystemNoticeController {

    @Resource
    private ImSystemNoticeService imSystemNoticeService;

    @GetMapping("/selectOne")
    @Operation(summary = "根据通知ID获取系统通知", description = "按 noticeId 查询系统通知")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "成功",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ImSystemNoticePo.class)))
    })
    public Mono<ImSystemNoticePo> getOne(@RequestParam("noticeId") @NotNull @Positive Long noticeId) {
        log.debug("查询系统通知: event=database.system.notice action=get status=received noticeId={}", noticeId);
        return Mono.fromCallable(() -> imSystemNoticeService.queryOne(noticeId)).subscribeOn(Schedulers.boundedElastic());
    }

    @PostMapping("/selectListByIds")
    @Operation(summary = "批量获取系统通知", description = "按 noticeId 列表批量查询系统通知")
    public Mono<List<ImSystemNoticePo>> listByIds(@RequestBody @NotEmpty List<@NotNull @Positive Long> noticeIds) {
        log.debug("批量查询系统通知: event=database.system.notice action=listByIds status=received count={}", noticeIds.size());
        return Mono.fromCallable(() -> imSystemNoticeService.queryListByIds(noticeIds)).subscribeOn(Schedulers.boundedElastic());
    }

    @PostMapping("/insert")
    @Operation(summary = "创建系统通知", description = "新增系统通知")
    public Mono<Boolean> create(@RequestBody @Valid ImSystemNoticePo noticePo) {
        log.info("创建系统通知: event=database.system.notice action=create status=received noticeId={}", noticePo.getNoticeId());
        return Mono.fromCallable(() -> imSystemNoticeService.create(noticePo)).subscribeOn(Schedulers.boundedElastic());
    }

    @PostMapping("/batchInsert")
    @Operation(summary = "批量创建系统通知", description = "批量新增系统通知")
    public Mono<Boolean> createBatch(@RequestBody @NotEmpty List<@Valid ImSystemNoticePo> noticePoList) {
        log.info("批量创建系统通知: event=database.system.notice action=createBatch status=received count={}", noticePoList.size());
        return Mono.fromCallable(() -> imSystemNoticeService.createBatch(noticePoList)).subscribeOn(Schedulers.boundedElastic());
    }

    @PutMapping("/update")
    @Operation(summary = "更新系统通知", description = "按 noticeId 更新系统通知")
    public Mono<Boolean> update(@RequestBody @Valid ImSystemNoticePo noticePo) {
        log.info("更新系统通知: event=database.system.notice action=update status=received noticeId={}", noticePo.getNoticeId());
        return Mono.fromCallable(() -> imSystemNoticeService.modify(noticePo)).subscribeOn(Schedulers.boundedElastic());
    }

    @DeleteMapping("/deleteById")
    @Operation(summary = "删除系统通知", description = "按 noticeId 删除系统通知")
    public Mono<Boolean> delete(@RequestParam("noticeId") @NotNull @Positive Long noticeId) {
        log.info("删除系统通知: event=database.system.notice action=delete status=received noticeId={}", noticeId);
        return Mono.fromCallable(() -> imSystemNoticeService.removeOne(noticeId)).subscribeOn(Schedulers.boundedElastic());
    }
}

