package com.xy.lucky.database.web.controller;

import com.xy.lucky.database.web.security.SecurityInner;
import com.xy.lucky.database.web.service.ImSystemNoticeUserService;
import com.xy.lucky.domain.po.ImSystemNoticeUserPo;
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
@RequestMapping("/api/{version}/database/system/notice/user")
@Tag(name = "ImSystemNoticeUser", description = "系统通知-用户数据库接口")
@Validated
public class ImSystemNoticeUserController {

    @Resource
    private ImSystemNoticeUserService imSystemNoticeUserService;

    @GetMapping("/selectOne")
    @Operation(summary = "根据主键获取通知用户记录", description = "按 id 查询通知-用户记录")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "成功",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ImSystemNoticeUserPo.class)))
    })
    public Mono<ImSystemNoticeUserPo> getOne(@RequestParam("id") @NotNull @Positive Long id) {
        log.debug("查询通知用户记录: event=database.system.notice.user action=get status=received id={}", id);
        return Mono.fromCallable(() -> imSystemNoticeUserService.queryOne(id)).subscribeOn(Schedulers.boundedElastic());
    }

    @GetMapping("/selectListByUserId")
    @Operation(summary = "按用户查询通知列表", description = "按 userId 查询通知-用户记录（可选 readStatus 过滤）")
    public Mono<List<ImSystemNoticeUserPo>> listByUserId(@RequestParam("userId") @NotNull @Positive Long userId,
                                                         @RequestParam(value = "readStatus", required = false) Short readStatus) {
        log.debug("查询用户通知列表: event=database.system.notice.user action=listByUser status=received userId={} readStatus={}", userId, readStatus);
        return Mono.fromCallable(() -> imSystemNoticeUserService.queryListByUserId(userId, readStatus)).subscribeOn(Schedulers.boundedElastic());
    }

    @PostMapping("/insert")
    @Operation(summary = "创建通知用户记录", description = "新增通知-用户记录")
    public Mono<Boolean> create(@RequestBody @Valid ImSystemNoticeUserPo noticeUserPo) {
        log.info("创建通知用户记录: event=database.system.notice.user action=create status=received id={}", noticeUserPo.getId());
        return Mono.fromCallable(() -> imSystemNoticeUserService.create(noticeUserPo)).subscribeOn(Schedulers.boundedElastic());
    }

    @PostMapping("/batchInsert")
    @Operation(summary = "批量创建通知用户记录", description = "批量新增通知-用户记录")
    public Mono<Boolean> createBatch(@RequestBody @NotEmpty List<@Valid ImSystemNoticeUserPo> noticeUserPoList) {
        log.info("批量创建通知用户记录: event=database.system.notice.user action=createBatch status=received count={}", noticeUserPoList.size());
        return Mono.fromCallable(() -> imSystemNoticeUserService.createBatch(noticeUserPoList)).subscribeOn(Schedulers.boundedElastic());
    }

    @PutMapping("/update")
    @Operation(summary = "更新通知用户记录", description = "按 id 更新通知-用户记录")
    public Mono<Boolean> update(@RequestBody @Valid ImSystemNoticeUserPo noticeUserPo) {
        log.info("更新通知用户记录: event=database.system.notice.user action=update status=received id={}", noticeUserPo.getId());
        return Mono.fromCallable(() -> imSystemNoticeUserService.modify(noticeUserPo)).subscribeOn(Schedulers.boundedElastic());
    }

    @DeleteMapping("/deleteById")
    @Operation(summary = "删除通知用户记录", description = "按 id 删除通知-用户记录")
    public Mono<Boolean> delete(@RequestParam("id") @NotNull @Positive Long id) {
        log.info("删除通知用户记录: event=database.system.notice.user action=delete status=received id={}", id);
        return Mono.fromCallable(() -> imSystemNoticeUserService.removeOne(id)).subscribeOn(Schedulers.boundedElastic());
    }
}

