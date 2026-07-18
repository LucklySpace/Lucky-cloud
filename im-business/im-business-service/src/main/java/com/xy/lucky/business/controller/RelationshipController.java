package com.xy.lucky.business.controller;

import com.xy.lucky.business.api.dto.relationship.*;
import com.xy.lucky.business.api.validation.ValidationGroups;
import com.xy.lucky.business.api.vo.common.BooleanResultVo;
import com.xy.lucky.business.api.vo.relationship.*;
import com.xy.lucky.business.service.RelationshipService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Parameters;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Scheduler;
import reactor.core.scheduler.Schedulers;

import java.util.concurrent.Executor;

@Slf4j
@Validated
@RestController
@RequestMapping({"/api/relationship", "/api/{version}/relationship"})
@Tag(name = "relationship", description = "用户关系")
@RequiredArgsConstructor
public class RelationshipController {

    private final RelationshipService relationshipService;

    @Qualifier("virtualThreadExecutor")
    private final Executor virtualThreadExecutor;

    private Scheduler getScheduler() {
        return Schedulers.fromExecutor(virtualThreadExecutor);
    }

    @GetMapping("/contacts/list")
    @Operation(summary = "查询好友列表", description = "获取用户的好友列表")
    @Parameters({
            @Parameter(name = "userId", description = "用户ID", required = true, in = ParameterIn.QUERY),
            @Parameter(name = "sequence", description = "消息序列号", required = false, in = ParameterIn.QUERY)
    })
    public Mono<ContactsListVo> contacts(@Valid @ModelAttribute ContactsQueryDto query) {
        return Mono.fromCallable(() -> relationshipService.contacts(query.getUserId(), query.getSequence()))
                .subscribeOn(getScheduler());
    }

    @GetMapping("/groups/list")
    @Operation(summary = "查询群组列表", description = "获取用户加入的群组列表")
    @Parameters({
            @Parameter(name = "userId", description = "用户ID", required = true, in = ParameterIn.QUERY)
    })
    public Mono<GroupsListVo> groups(@Valid @ModelAttribute UserIdQueryDto query) {
        return Mono.fromCallable(() -> relationshipService.groups(query.getUserId()))
                .subscribeOn(getScheduler());
    }

    @GetMapping("/newFriends/list")
    @Operation(summary = "查询好友请求列表", description = "获取收到的好友请求列表")
    @Parameters({
            @Parameter(name = "userId", description = "用户ID", required = true, in = ParameterIn.QUERY)
    })
    public Mono<NewFriendsListVo> newFriends(@Valid @ModelAttribute UserIdQueryDto query) {
        return Mono.fromCallable(() -> relationshipService.newFriends(query.getUserId()))
                .subscribeOn(getScheduler());
    }

    @PostMapping("/getFriendInfo")
    @Operation(summary = "查询好友信息", description = "获取指定好友的详细信息")
    public Mono<FriendProfileVo> getFriendInfo(
            @RequestBody @Validated(ValidationGroups.Query.class) FriendDetailQueryDto request) {
        return Mono.fromCallable(() -> relationshipService.getFriendInfo(request))
                .subscribeOn(getScheduler());
    }

    @PostMapping("/search/getFriendInfoList")
    @Operation(summary = "搜索用户", description = "根据关键词搜索用户列表")
    public Mono<FriendSearchListVo> getFriendInfoList(@RequestBody @Valid FriendSearchDto request) {
        return Mono.fromCallable(() -> relationshipService.getFriendInfoList(request))
                .subscribeOn(getScheduler());
    }

    @PostMapping("/requestContact")
    @Operation(summary = "添加好友", description = "发送好友请求")
    public Mono<FriendApplyVo> addFriend(
            @RequestBody @Validated(ValidationGroups.Create.class) FriendAddDto request) {
        return Mono.fromCallable(() -> new FriendApplyVo(relationshipService.addFriend(request)))
                .subscribeOn(getScheduler());
    }

    @PostMapping("/approveContact")
    @Operation(summary = "审批好友请求", description = "同意或拒绝好友请求")
    public Mono<Void> approveFriend(
            @RequestBody @Validated(ValidationGroups.Approve.class) FriendApproveDto request) {
        return Mono.fromRunnable(() -> relationshipService.approveFriend(request))
                .subscribeOn(getScheduler())
                .then();
    }

    @PostMapping("/deleteFriendById")
    @Operation(summary = "删除好友", description = "删除好友关系")
    public Mono<Void> delFriend(@RequestBody @Validated(ValidationGroups.Delete.class) FriendDeleteDto request) {
        return Mono.fromRunnable(() -> relationshipService.delFriend(request))
                .subscribeOn(getScheduler())
                .then();
    }

    @PostMapping("/updateFriendRemark")
    @Operation(summary = "修改好友备注", description = "修改好友的备注名称")
    public Mono<BooleanResultVo> updateFriendRemark(
            @RequestBody @Validated(ValidationGroups.Update.class) FriendRemarkUpdateDto request) {
        return Mono.fromCallable(() -> relationshipService.updateFriendRemark(request))
                .subscribeOn(getScheduler());
    }

    @GetMapping("/blacklist/list")
    @Operation(summary = "黑名单列表", description = "查询自己拉黑的用户（不含已到期的临时拉黑）")
    public Mono<BlacklistVo> blacklist(@RequestParam Long userId) {
        return Mono.fromCallable(() -> relationshipService.blacklist(userId))
                .subscribeOn(getScheduler());
    }

    @PostMapping("/blockFriend")
    @Operation(summary = "拉黑", description = "单向拉黑：对方无感知，被拉黑者从自己的联系人列表隐藏")
    public Mono<BooleanResultVo> blockFriend(@RequestBody @Validated FriendBlockDto request) {
        return Mono.fromCallable(() -> relationshipService.blockFriend(request))
                .subscribeOn(getScheduler());
    }

    @PostMapping("/unblockFriend")
    @Operation(summary = "解除拉黑", description = "解除后对方恢复出现在联系人列表")
    public Mono<BooleanResultVo> unblockFriend(@RequestBody @Validated FriendBlockDto request) {
        return Mono.fromCallable(() -> relationshipService.unblockFriend(request))
                .subscribeOn(getScheduler());
    }
}
