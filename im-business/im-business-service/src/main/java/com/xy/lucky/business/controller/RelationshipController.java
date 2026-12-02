package com.xy.lucky.business.controller;

import com.xy.lucky.business.api.dto.relationship.*;
import com.xy.lucky.business.api.validation.ValidationGroups;
import com.xy.lucky.business.api.vo.common.BooleanResultVo;
import com.xy.lucky.business.api.vo.relationship.*;
import com.xy.lucky.business.service.RelationshipService;
import com.xy.lucky.business.web.CurrentUserId;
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
@RequestMapping("/api/{version}/relationship")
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
    public Mono<ContactsListVo> contacts(@CurrentUserId Long currentUserId,
                                         @Valid @ModelAttribute ContactsQueryDto query) {
        log.debug("查询好友列表: event=business.friend action=list status=received sequence={}", query.getSequence());
        // 恒查本人好友列表：userId 取可信身份，忽略客户端自报，杜绝越权读他人社交图
        return Mono.fromCallable(() -> relationshipService.contacts(currentUserId, query.getSequence()))
                .subscribeOn(getScheduler());
    }

    @GetMapping("/groups/list")
    @Operation(summary = "查询群组列表", description = "获取用户加入的群组列表")
    @Parameters({
            @Parameter(name = "userId", description = "用户ID", required = true, in = ParameterIn.QUERY)
    })
    public Mono<GroupsListVo> groups(@CurrentUserId Long currentUserId,
                                     @Valid @ModelAttribute UserIdQueryDto query) {
        log.debug("查询群组列表: event=business.friend action=list-groups status=received");
        return Mono.fromCallable(() -> relationshipService.groups(currentUserId))
                .subscribeOn(getScheduler());
    }

    @GetMapping("/newFriends/list")
    @Operation(summary = "查询好友请求列表", description = "获取收到的好友请求列表")
    @Parameters({
            @Parameter(name = "userId", description = "用户ID", required = true, in = ParameterIn.QUERY)
    })
    public Mono<NewFriendsListVo> newFriends(@CurrentUserId Long currentUserId,
                                             @Valid @ModelAttribute UserIdQueryDto query) {
        log.debug("查询好友请求列表: event=business.friend action=list-apply status=received");
        return Mono.fromCallable(() -> relationshipService.newFriends(currentUserId))
                .subscribeOn(getScheduler());
    }

    @PostMapping("/getFriendInfo")
    @Operation(summary = "查询好友信息", description = "获取指定好友的详细信息")
    public Mono<FriendProfileVo> getFriendInfo(@CurrentUserId Long currentUserId,
            @RequestBody @Validated(ValidationGroups.Query.class) FriendDetailQueryDto request) {
        log.debug("查询好友信息: event=business.friend action=query status=received toId={}", request.getToId());
        request.setFromId(currentUserId); // 请求者(fromId)恒为可信当前用户，防以他人视角查关系
        return Mono.fromCallable(() -> relationshipService.getFriendInfo(request))
                .subscribeOn(getScheduler());
    }

    @PostMapping("/search/getFriendInfoList")
    @Operation(summary = "搜索用户", description = "根据关键词搜索用户列表")
    public Mono<FriendSearchListVo> getFriendInfoList(@CurrentUserId Long currentUserId,
                                                      @RequestBody @Valid FriendSearchDto request) {
        // 与其它接口一致：搜索必须带可信身份（仅登录用户可找人），身份本身不参与检索条件
        log.debug("搜索用户: event=business.friend action=search status=received userId={}", currentUserId);
        return Mono.fromCallable(() -> relationshipService.getFriendInfoList(request))
                .subscribeOn(getScheduler());
    }

    @PostMapping("/requestContact")
    @Operation(summary = "添加好友", description = "发送好友请求")
    public Mono<FriendApplyVo> addFriend(@CurrentUserId Long currentUserId,
            @RequestBody @Validated(ValidationGroups.Create.class) FriendAddDto request) {
        log.info("添加好友: event=business.friend action=apply status=received toId={}", request.getToId());
        request.setFromId(currentUserId); // 申请人恒为可信当前用户，防冒名加好友
        return Mono.fromCallable(() -> new FriendApplyVo(relationshipService.addFriend(request)))
                .subscribeOn(getScheduler());
    }

    @PostMapping("/approveContact")
    @Operation(summary = "审批好友请求", description = "同意或拒绝好友请求")
    public Mono<Void> approveFriend(@CurrentUserId Long currentUserId,
            @RequestBody @Validated(ValidationGroups.Approve.class) FriendApproveDto request) {
        log.info("审批好友请求: event=business.friend action=approve status=received requestId={} approveStatus={}", request.getId(), request.getApproveStatus());
        // 审批者恒为可信当前用户；服务内校验其必须是该请求收件人，杜绝按 id 越权审批他人邀请
        return Mono.fromRunnable(() -> relationshipService.approveFriend(request, currentUserId))
                .subscribeOn(getScheduler())
                .then();
    }

    @PostMapping("/deleteFriendById")
    @Operation(summary = "删除好友", description = "删除好友关系")
    public Mono<Void> delFriend(@CurrentUserId Long currentUserId,
                                @RequestBody @Validated(ValidationGroups.Delete.class) FriendDeleteDto request) {
        log.info("删除好友: event=business.friend action=delete status=received toId={}", request.getToId());
        request.setFromId(currentUserId); // 只能删自己的好友关系
        return Mono.fromRunnable(() -> relationshipService.delFriend(request))
                .subscribeOn(getScheduler())
                .then();
    }

    @PostMapping("/updateFriendRemark")
    @Operation(summary = "修改好友备注", description = "修改好友的备注名称")
    public Mono<BooleanResultVo> updateFriendRemark(@CurrentUserId Long currentUserId,
            @RequestBody @Validated(ValidationGroups.Update.class) FriendRemarkUpdateDto request) {
        log.info("修改好友备注: event=business.friend action=update-remark status=received toId={}", request.getToId());
        request.setFromId(currentUserId); // 只能改自己给好友的备注
        return Mono.fromCallable(() -> relationshipService.updateFriendRemark(request))
                .subscribeOn(getScheduler());
    }

    @GetMapping("/blacklist/list")
    @Operation(summary = "黑名单列表", description = "查询自己拉黑的用户（不含已到期的临时拉黑）")
    public Mono<BlacklistVo> blacklist(@CurrentUserId Long currentUserId) {
        log.debug("查询黑名单: event=business.friend action=list-blacklist status=received");
        // 只查自己的黑名单：userId 取可信身份（原 @RequestParam userId 可传他人 → 越权）
        return Mono.fromCallable(() -> relationshipService.blacklist(currentUserId))
                .subscribeOn(getScheduler());
    }

    @PostMapping("/blockFriend")
    @Operation(summary = "拉黑", description = "单向拉黑：对方无感知，被拉黑者从自己的联系人列表隐藏")
    public Mono<BooleanResultVo> blockFriend(@CurrentUserId Long currentUserId,
                                             @RequestBody @Validated FriendBlockDto request) {
        log.info("拉黑好友: event=business.friend action=block status=received toId={}", request.getToId());
        request.setFromId(currentUserId); // 拉黑者恒为本人
        return Mono.fromCallable(() -> relationshipService.blockFriend(request))
                .subscribeOn(getScheduler());
    }

    @PostMapping("/unblockFriend")
    @Operation(summary = "解除拉黑", description = "解除后对方恢复出现在联系人列表")
    public Mono<BooleanResultVo> unblockFriend(@CurrentUserId Long currentUserId,
                                               @RequestBody @Validated FriendBlockDto request) {
        log.info("解除拉黑: event=business.friend action=unblock status=received toId={}", request.getToId());
        request.setFromId(currentUserId); // 解除拉黑者恒为本人
        return Mono.fromCallable(() -> relationshipService.unblockFriend(request))
                .subscribeOn(getScheduler());
    }
}
