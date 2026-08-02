package com.xy.lucky.database.web.controller;

import com.xy.lucky.database.web.service.ImGroupExtService;
import com.xy.lucky.domain.po.ImGroupExtPo;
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

/**
 * 群扩展配置控制器。
 */
@Slf4j
@RestController
@Validated
@RequestMapping("/api/{version}/database/group/ext")
@Tag(name = "ImGroupExt", description = "群扩展配置数据库接口")
public class ImGroupExtController {

    @Resource
    private ImGroupExtService imGroupExtService;

    /**
     * 查询群扩展配置。
     *
     * @param groupId 群 ID
     * @return 群扩展配置
     */
    @GetMapping("/selectOne")
    @Operation(summary = "查询群扩展配置", description = "根据群 ID 查询群扩展配置")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "成功",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ImGroupExtPo.class)))
    })
    public Mono<ImGroupExtPo> selectOne(@RequestParam("groupId") @NotNull @Positive Long groupId) {
        log.debug("查询群扩展配置: event=database.group.ext action=get status=received groupId={}", groupId);
        return Mono.fromCallable(() -> imGroupExtService.queryOne(groupId)).subscribeOn(Schedulers.boundedElastic());
    }

    /**
     * 创建群扩展配置。
     *
     * @param groupExtPo 群扩展配置
     * @return 是否成功
     */
    @PostMapping("/insert")
    @Operation(summary = "创建群扩展配置", description = "为群新增扩展配置")
    public Mono<Boolean> insert(@RequestBody @Valid ImGroupExtPo groupExtPo) {
        log.info("创建群扩展配置: event=database.group.ext action=create status=received groupId={}", groupExtPo.getGroupId());
        return Mono.fromCallable(() -> imGroupExtService.create(groupExtPo)).subscribeOn(Schedulers.boundedElastic());
    }

    /**
     * 更新群扩展配置。
     *
     * @param groupExtPo 群扩展配置
     * @return 是否成功
     */
    @PutMapping("/update")
    @Operation(summary = "更新群扩展配置", description = "根据群 ID 更新扩展配置")
    public Mono<Boolean> update(@RequestBody @Valid ImGroupExtPo groupExtPo) {
        log.info("更新群扩展配置: event=database.group.ext action=update status=received groupId={}", groupExtPo.getGroupId());
        return Mono.fromCallable(() -> imGroupExtService.modify(groupExtPo)).subscribeOn(Schedulers.boundedElastic());
    }
}
