package com.xy.lucky.database.web.controller;

import com.xy.lucky.database.web.security.SecurityInner;
import com.xy.lucky.database.web.service.ImGroupMemberService;
import com.xy.lucky.domain.po.ImGroupMemberPo;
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
@RequestMapping("/api/{version}/database/group/member")
@Tag(name = "ImGroupMember", description = "群成员数据库接口")
@Validated
public class ImGroupMemberController {

    @Resource
    private ImGroupMemberService imGroupMemberService;

    /**
     * 查询群成员
     *
     * @param groupId 群id
     * @return 群成员信息
     */
    @GetMapping("/selectList")
    @Operation(summary = "查询群成员列表", description = "根据群ID查询群成员列表")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "成功",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ImGroupMemberPo.class)))
    })
    public Mono<List<ImGroupMemberPo>> listGroupMembers(@RequestParam("groupId") @NotNull @Positive Long groupId) {
        log.debug("查询群成员列表: event=database.group.member action=list status=received groupId={}", groupId);
        return Mono.fromCallable(() -> imGroupMemberService.queryList(groupId)).subscribeOn(Schedulers.boundedElastic());
    }

    /**
     * 获取群成员信息
     *
     * @param groupId  群id
     * @param userId   成员用户ID
     * @return 群成员信息
     */
    @GetMapping("/selectOne")
    @Operation(summary = "根据群ID与成员ID获取群成员信息", description = "返回单个群成员信息")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "成功",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ImGroupMemberPo.class))),
            @ApiResponse(responseCode = "404", description = "未找到")
    })
    public Mono<ImGroupMemberPo> getGroupMember(@RequestParam("groupId") @NotNull @Positive Long groupId,
                                                @RequestParam("userId") @NotNull @Positive Long userId) {
        log.debug("查询群成员: event=database.group.member action=get status=received groupId={} userId={}", groupId, userId);
        return Mono.fromCallable(() -> imGroupMemberService.queryOne(groupId, userId)).subscribeOn(Schedulers.boundedElastic());
    }

    /**
     * 插入群成员信息
     *
     * @param groupMember 群成员信息
     * @return 是否插入成功
     */
    @PostMapping("/insert")
    @Operation(summary = "添加群成员", description = "新增群成员")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "创建成功")
    })
    public Mono<Boolean> createGroupMember(@RequestBody @Valid ImGroupMemberPo groupMember) {
        log.info("添加群成员: event=database.group.member action=create status=received id={}", groupMember.getId());
        return Mono.fromCallable(() -> imGroupMemberService.create(groupMember)).subscribeOn(Schedulers.boundedElastic());
    }

    /**
     * 批量插入群成员
     *
     * @param groupMemberList 群成员信息
     */
    @PostMapping("/batchInsert")
    @Operation(summary = "批量添加群成员", description = "批量新增群成员")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "创建成功")
    })
    public Mono<Boolean> createGroupMembersBatch(@RequestBody @NotEmpty List<@Valid ImGroupMemberPo> groupMemberList) {
        log.info("批量添加群成员: event=database.group.member action=createBatch status=received count={}", groupMemberList.size());
        return Mono.fromCallable(() -> imGroupMemberService.createBatch(groupMemberList)).subscribeOn(Schedulers.boundedElastic());
    }

    /**
     * 更新群成员信息
     *
     * @param groupMember 群成员信息
     * @return 是否更新成功
     */
    @PutMapping("/update")
    @Operation(summary = "更新群成员信息", description = "根据ID更新群成员信息")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "更新成功")
    })
    public Mono<Boolean> updateGroupMember(@RequestBody @Valid ImGroupMemberPo groupMember) {
        log.info("更新群成员: event=database.group.member action=update status=received id={}", groupMember.getId());
        return Mono.fromCallable(() -> imGroupMemberService.modify(groupMember)).subscribeOn(Schedulers.boundedElastic());
    }

    /**
     * 删除群成员信息
     *
     * @param id 群成员主键ID
     * @return 是否删除成功
     */
    @DeleteMapping("/deleteById")
    @Operation(summary = "删除群成员", description = "根据ID删除群成员")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "删除成功"),
            @ApiResponse(responseCode = "404", description = "未找到")
    })
    public Mono<Boolean> deleteGroupMemberById(@RequestParam("id") @NotNull @Positive Long id) {
        log.info("删除群成员: event=database.group.member action=delete status=received id={}", id);
        return Mono.fromCallable(() -> imGroupMemberService.removeOne(id)).subscribeOn(Schedulers.boundedElastic());
    }

}
