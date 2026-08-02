package com.xy.lucky.database.web.controller;

import com.xy.lucky.database.web.service.ImGroupNoticeService;
import com.xy.lucky.domain.po.ImGroupNoticePo;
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

/**
 * 群公告控制器。
 */
@Slf4j
@RestController
@Validated
@RequestMapping("/api/{version}/database/group/notice")
@Tag(name = "ImGroupNotice", description = "群公告数据库接口")
public class ImGroupNoticeController {

    @Resource
    private ImGroupNoticeService imGroupNoticeService;

    /**
     * 查询群公告列表。
     *
     * @param groupId 群 ID
     * @return 公告列表
     */
    @GetMapping("/selectList")
    @Operation(summary = "查询群公告列表", description = "根据群 ID 查询群公告列表")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "成功",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ImGroupNoticePo.class)))
    })
    public Mono<List<ImGroupNoticePo>> selectList(@RequestParam("groupId") @NotNull @Positive Long groupId) {
        log.debug("查询群公告列表: event=database.group.notice action=list status=received groupId={}", groupId);
        return Mono.fromCallable(() -> imGroupNoticeService.queryList(groupId)).subscribeOn(Schedulers.boundedElastic());
    }

    /**
     * 查询置顶公告。
     *
     * @param groupId 群 ID
     * @return 置顶公告
     */
    @GetMapping("/selectTop")
    @Operation(summary = "查询置顶群公告", description = "根据群 ID 查询当前置顶公告")
    public Mono<ImGroupNoticePo> selectTop(@RequestParam("groupId") @NotNull @Positive Long groupId) {
        log.debug("查询置顶群公告: event=database.group.notice action=getTop status=received groupId={}", groupId);
        return Mono.fromCallable(() -> imGroupNoticeService.queryTopOne(groupId)).subscribeOn(Schedulers.boundedElastic());
    }

    /**
     * 创建群公告。
     *
     * @param noticePo 公告
     * @return 是否成功
     */
    @PostMapping("/insert")
    @Operation(summary = "创建群公告", description = "新增群公告")
    public Mono<Boolean> insert(@RequestBody @Valid ImGroupNoticePo noticePo) {
        log.info("创建群公告: event=database.group.notice action=create status=received id={}", noticePo.getId());
        return Mono.fromCallable(() -> imGroupNoticeService.create(noticePo)).subscribeOn(Schedulers.boundedElastic());
    }

    /**
     * 更新群公告。
     *
     * @param noticePo 公告
     * @return 是否成功
     */
    @PutMapping("/update")
    @Operation(summary = "更新群公告", description = "根据主键更新群公告")
    public Mono<Boolean> update(@RequestBody @Valid ImGroupNoticePo noticePo) {
        log.info("更新群公告: event=database.group.notice action=update status=received id={}", noticePo.getId());
        return Mono.fromCallable(() -> imGroupNoticeService.modify(noticePo)).subscribeOn(Schedulers.boundedElastic());
    }
}
