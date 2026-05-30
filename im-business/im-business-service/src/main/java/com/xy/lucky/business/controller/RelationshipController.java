package com.xy.lucky.business.controller;

import com.xy.lucky.business.api.dto.relationship.*;
import com.xy.lucky.business.api.vo.common.BooleanResultVo;
import com.xy.lucky.business.api.vo.relationship.*;
import com.xy.lucky.business.api.mapper.RelationshipApiMapper;
import com.xy.lucky.business.domain.dto.validation.ValidationGroups;
import com.xy.lucky.business.service.RelationshipService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Parameters;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Scheduler;
import reactor.core.scheduler.Schedulers;

import java.util.concurrent.Executor;

/**
 * 关系链控制器：好友、群列表与好友申请等接口的 API 层适配。
 */
@Slf4j
@Validated
@RestController
@RequestMapping({"/api/relationship", "/api/{version}/relationship"})
@Tag(name = "relationship", description = "用户关系")
public class RelationshipController {

    @Resource
    private RelationshipService relationshipService;

    @Resource
    private RelationshipApiMapper relationshipApiMapper;

    @Resource
    @Qualifier("virtualThreadExecutor")
    private Executor virtualThreadExecutor;

    private Scheduler getScheduler() {
        return Schedulers.fromExecutor(virtualThreadExecutor);
    }

    @GetMapping("/contacts/list")
    @Operation(summary = "查询好友列表", description = "获取用户的好友列表")
    @Parameters({
            @Parameter(name = "userId", description = "用户ID", required = true, in = ParameterIn.QUERY),
            @Parameter(name = "sequence", description = "消息序列号", required = false, in = ParameterIn.QUERY)
    })
    public Mono<ContactsListVo> contacts(@Valid @ModelAttribute RelationshipContactsQueryDto query) {
        return Mono.fromCallable(() ->
                        relationshipApiMapper.toContactsListVo(
                                relationshipService.contacts(query.getUserId(), query.getSequence())))
                .subscribeOn(getScheduler());
    }

    @GetMapping("/groups/list")
    @Operation(summary = "查询群组列表", description = "获取用户加入的群组列表")
    @Parameters({
            @Parameter(name = "userId", description = "用户ID", required = true, in = ParameterIn.QUERY)
    })
    public Mono<GroupsListVo> groups(@Valid @ModelAttribute RelationshipUserIdQueryDto query) {
        return Mono.fromCallable(() ->
                        relationshipApiMapper.toGroupsListVo(relationshipService.groups(query.getUserId())))
                .subscribeOn(getScheduler());
    }

    @GetMapping("/newFriends/list")
    @Operation(summary = "查询好友请求列表", description = "获取收到的好友请求列表")
    @Parameters({
            @Parameter(name = "userId", description = "用户ID", required = true, in = ParameterIn.QUERY)
    })
    public Mono<NewFriendsListVo> newFriends(@Valid @ModelAttribute RelationshipUserIdQueryDto query) {
        return Mono.fromCallable(() ->
                        relationshipApiMapper.toNewFriendsListVo(relationshipService.newFriends(query.getUserId())))
                .subscribeOn(getScheduler());
    }

    @PostMapping("/getFriendInfo")
    @Operation(summary = "查询好友信息", description = "获取指定好友的详细信息")
    @Parameters({
            @Parameter(name = "body", description = "好友查询条件", required = true, in = ParameterIn.DEFAULT)
    })
    public Mono<FriendProfileVo> getFriendInfo(
            @RequestBody @Validated(ValidationGroups.Query.class) FriendDetailQueryDto request) {
        return Mono.fromCallable(() ->
                        relationshipApiMapper.toFriendProfileVo(
                                relationshipService.getFriendInfo(relationshipApiMapper.toFriendDto(request))))
                .subscribeOn(getScheduler());
    }

    @PostMapping("/search/getFriendInfoList")
    @Operation(summary = "搜索用户", description = "根据关键词搜索用户列表")
    @Parameters({
            @Parameter(name = "body", description = "搜索条件", required = true, in = ParameterIn.DEFAULT)
    })
    public Mono<FriendSearchListVo> getFriendInfoList(@RequestBody @Valid FriendSearchDto request) {
        return Mono.fromCallable(() ->
                        relationshipApiMapper.toFriendSearchListVo(
                                relationshipService.getFriendInfoList(relationshipApiMapper.toFriendDto(request))))
                .subscribeOn(getScheduler());
    }

    @PostMapping("/requestContact")
    @Operation(summary = "添加好友", description = "发送好友请求")
    @Parameters({
            @Parameter(name = "body", description = "好友请求信息", required = true, in = ParameterIn.DEFAULT)
    })
    public Mono<FriendApplyVo> addFriend(
            @RequestBody @Validated(ValidationGroups.Create.class) FriendAddDto request) {
        return Mono.fromCallable(() ->
                        new FriendApplyVo(relationshipService.addFriend(relationshipApiMapper.toFriendRequestDto(request))))
                .subscribeOn(getScheduler());
    }

    @PostMapping("/approveContact")
    @Operation(summary = "审批好友请求", description = "同意或拒绝好友请求")
    @Parameters({
            @Parameter(name = "body", description = "审批信息", required = true, in = ParameterIn.DEFAULT)
    })
    public Mono<Void> approveFriend(
            @RequestBody @Validated(ValidationGroups.Approve.class) FriendApproveDto request) {
        return Mono.fromRunnable(() ->
                        relationshipService.approveFriend(relationshipApiMapper.toFriendRequestDto(request)))
                .subscribeOn(getScheduler())
                .then();
    }

    @PostMapping("/deleteFriendById")
    @Operation(summary = "删除好友", description = "删除好友关系")
    @Parameters({
            @Parameter(name = "body", description = "好友信息", required = true, in = ParameterIn.DEFAULT)
    })
    public Mono<Void> delFriend(@RequestBody @Validated(ValidationGroups.Delete.class) FriendDeleteDto request) {
        return Mono.fromRunnable(() ->
                        relationshipService.delFriend(relationshipApiMapper.toFriendDto(request)))
                .subscribeOn(getScheduler())
                .then();
    }

    @PostMapping("/updateFriendRemark")
    @Operation(summary = "修改好友备注", description = "修改好友的备注名称")
    @Parameters({
            @Parameter(name = "body", description = "好友信息", required = true, in = ParameterIn.DEFAULT)
    })
    public Mono<BooleanResultVo> updateFriendRemark(
            @RequestBody @Validated(ValidationGroups.Update.class) FriendRemarkUpdateDto request) {
        return Mono.fromCallable(() ->
                        new BooleanResultVo(Boolean.TRUE.equals(
                                relationshipService.updateFriendRemark(relationshipApiMapper.toFriendDto(request)))))
                .subscribeOn(getScheduler());
    }
}
