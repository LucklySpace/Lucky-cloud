package com.xy.lucky.database.web.controller;


import com.xy.lucky.database.web.security.SecurityInner;
import com.xy.lucky.database.web.service.ImFriendshipRequestService;
import com.xy.lucky.domain.po.ImFriendshipRequestPo;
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
import jakarta.validation.constraints.PositiveOrZero;
import lombok.extern.slf4j.Slf4j;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.List;

@Slf4j
@SecurityInner
@RestController
@RequestMapping("/api/{version}/database/friend/request")
@Tag(name = "ImFriendShipRequest", description = "好友关系数据库接口")
@Validated
public class ImFriendShipRequestController {

    @Resource
    private ImFriendshipRequestService imFriendshipRequestService;

    @GetMapping("/selectList")
    @Operation(summary = "查询好友请求列表", description = "根据用户ID查询收到的好友请求")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "成功",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ImFriendshipRequestPo.class)))
    })
    public Mono<List<ImFriendshipRequestPo>> listFriendshipRequests(@RequestParam("targetId") @NotNull @Positive Long targetId,
                                                                    @RequestParam(value = "minUpdateTimeMs", required = false) @PositiveOrZero Long minUpdateTimeMs) {
        log.debug("查询好友请求列表: event=database.friend.request action=list status=received targetId={} minUpdateTimeMs={}", targetId, minUpdateTimeMs);
        return Mono.fromCallable(() -> imFriendshipRequestService.queryList(targetId, minUpdateTimeMs)).subscribeOn(Schedulers.boundedElastic());
    }

    @GetMapping("/selectOne")
    @Operation(summary = "获取单个好友请求", description = "根据申请单号查询单个好友请求")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "成功",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ImFriendshipRequestPo.class))),
            @ApiResponse(responseCode = "404", description = "未找到")
    })
    public Mono<ImFriendshipRequestPo> getFriendshipRequest(@RequestParam("applyId") @NotNull @Positive Long applyId) {
        log.debug("查询好友请求: event=database.friend.request action=get status=received applyId={}", applyId);
        return Mono.fromCallable(() -> imFriendshipRequestService.queryOne(applyId)).subscribeOn(Schedulers.boundedElastic());
    }

    @PostMapping("/insert")
    @Operation(summary = "创建好友请求", description = "新增一条好友请求")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "创建成功")
    })
    public Mono<Boolean> createFriendshipRequest(@RequestBody @Valid ImFriendshipRequestPo requestPo) {
        log.info("创建好友请求: event=database.friend.request action=create status=received id={}", requestPo.getId());
        return Mono.fromCallable(() -> imFriendshipRequestService.create(requestPo)).subscribeOn(Schedulers.boundedElastic());
    }

    @PutMapping("/update")
    @Operation(summary = "更新好友请求", description = "根据ID更新好友请求状态或内容")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "更新成功")
    })
    public Mono<Boolean> updateFriendshipRequest(@RequestBody @Valid ImFriendshipRequestPo requestPo) {
        log.info("更新好友请求: event=database.friend.request action=update status=received id={}", requestPo.getId());
        return Mono.fromCallable(() -> imFriendshipRequestService.modify(requestPo)).subscribeOn(Schedulers.boundedElastic());
    }

    @DeleteMapping("/deleteById")
    @Operation(summary = "删除好友请求", description = "根据请求ID删除好友请求")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "删除成功"),
            @ApiResponse(responseCode = "404", description = "未找到")
    })
    public Mono<Boolean> deleteFriendshipRequestById(@RequestParam("id") @NotNull @Positive Long id) {
        log.info("删除好友请求: event=database.friend.request action=delete status=received id={}", id);
        return Mono.fromCallable(() -> imFriendshipRequestService.removeOne(id)).subscribeOn(Schedulers.boundedElastic());
    }

}
