package com.xy.lucky.database.web.controller;

import com.xy.lucky.database.web.security.SecurityInner;
import com.xy.lucky.database.web.service.ImGroupInviteRequestService;
import com.xy.lucky.domain.po.ImGroupInviteRequestPo;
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
import jakarta.validation.constraints.PositiveOrZero;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.List;

@Slf4j
@SecurityInner
@RestController
@RequestMapping("/api/{version}/database/group/invite")
@Tag(name = "ImFriendShip", description = "群邀请请求接口")
public class ImGroupInviteRequestController {

    @Resource
    private ImGroupInviteRequestService imGroupInviteRequestService;

    /**
     * 获取群申请
     */
    @GetMapping("/selectOne")
    @Operation(summary = "根据申请单号获取群申请", description = "返回指定申请单号的群申请")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "成功",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ImGroupInviteRequestPo.class))),
            @ApiResponse(responseCode = "404", description = "未找到")
    })
    public Mono<ImGroupInviteRequestPo> getOne(@RequestParam("applyId") @NotNull @Positive Long applyId) {
        log.debug("查询群申请: event=database.group.invite action=get status=received applyId={}", applyId);
        return Mono.fromCallable(() -> imGroupInviteRequestService.queryOne(applyId)).subscribeOn(Schedulers.boundedElastic());
    }

    @GetMapping("/selectList")
    @Operation(summary = "查询群申请列表", description = "按群ID查询群申请列表（可选状态/最小更新时间过滤）")
    public Mono<List<ImGroupInviteRequestPo>> list(@RequestParam("groupId") @NotNull @Positive Long groupId,
                                                   @RequestParam(value = "status", required = false) Short status,
                                                   @RequestParam(value = "minUpdateTimeMs", required = false) @PositiveOrZero Long minUpdateTimeMs) {
        log.debug("查询群申请列表: event=database.group.invite action=list status=received groupId={} inviteStatus={} minUpdateTimeMs={}", groupId, status, minUpdateTimeMs);
        return Mono.fromCallable(() -> imGroupInviteRequestService.queryList(groupId, status, minUpdateTimeMs)).subscribeOn(Schedulers.boundedElastic());
    }

    @PostMapping("/insert")
    @Operation(summary = "创建群申请", description = "新增群申请记录")
    public Mono<Boolean> create(@RequestBody @Valid ImGroupInviteRequestPo requestPo) {
        log.info("创建群申请: event=database.group.invite action=create status=received id={}", requestPo.getId());
        return Mono.fromCallable(() -> imGroupInviteRequestService.create(requestPo)).subscribeOn(Schedulers.boundedElastic());
    }

    @PostMapping("/batchInsert")
    @Operation(summary = "批量创建群申请", description = "批量新增群申请记录")
    public Mono<Boolean> createBatch(@RequestBody @NotEmpty List<@Valid ImGroupInviteRequestPo> requestPoList) {
        log.info("批量创建群申请: event=database.group.invite action=createBatch status=received count={}", requestPoList.size());
        return Mono.fromCallable(() -> imGroupInviteRequestService.createBatch(requestPoList)).subscribeOn(Schedulers.boundedElastic());
    }

    @PutMapping("/update")
    @Operation(summary = "更新群申请", description = "按主键ID更新群申请记录")
    public Mono<Boolean> update(@RequestBody @Valid ImGroupInviteRequestPo requestPo) {
        log.info("更新群申请: event=database.group.invite action=update status=received id={}", requestPo.getId());
        return Mono.fromCallable(() -> imGroupInviteRequestService.modify(requestPo)).subscribeOn(Schedulers.boundedElastic());
    }

    /**
     * 删除群申请
     */
    @DeleteMapping("/deleteById")
    @Operation(summary = "删除群申请", description = "按主键ID删除群申请记录")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "删除成功"),
            @ApiResponse(responseCode = "404", description = "未找到")
    })
    public Mono<Boolean> delete(@RequestParam("id") @NotNull @Positive Long id) {
        log.info("删除群申请: event=database.group.invite action=delete status=received id={}", id);
        return Mono.fromCallable(() -> imGroupInviteRequestService.removeOne(id)).subscribeOn(Schedulers.boundedElastic());
    }

}
