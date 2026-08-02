package com.xy.lucky.business.controller;

import com.xy.lucky.business.api.dto.group.*;
import com.xy.lucky.business.api.validation.ValidationGroups;
import com.xy.lucky.business.api.vo.common.BooleanResultVo;
import com.xy.lucky.business.api.vo.group.GroupDetailVo;
import com.xy.lucky.business.api.vo.group.GroupInviteRequestListVo;
import com.xy.lucky.business.api.vo.group.GroupMembersMapVo;
import com.xy.lucky.business.api.vo.group.GroupTextResultVo;
import com.xy.lucky.business.service.GroupService;
import com.xy.lucky.business.web.CurrentUserId;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Scheduler;
import reactor.core.scheduler.Schedulers;

import java.util.concurrent.Executor;

@Slf4j
@Validated
@RestController
@RequestMapping({"/api/group", "/api/{version}/group"})
@Tag(name = "group", description = "群聊")
@RequiredArgsConstructor
public class GroupController {

    private final GroupService groupService;

    @Qualifier("virtualThreadExecutor")
    private final Executor virtualThreadExecutor;

    private Scheduler getScheduler() {
        return Schedulers.fromExecutor(virtualThreadExecutor);
    }

    @PostMapping("/create")
    @Operation(summary = "创建群聊", description = "选择初始成员并创建群聊，返回群 ID")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "创建成功",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = GroupTextResultVo.class)))
    })
    public Mono<GroupTextResultVo> createGroup(@CurrentUserId Long uid, @RequestBody @Valid GroupCreateDto request) {
        log.info("创建群聊: event=business.group action=create status=received memberCount={}", request.getMemberIds().size());
        request.setUserId(uid);
        return Mono.fromCallable(() -> groupService.createGroup(request)).subscribeOn(getScheduler());
    }

    @PostMapping("/invite")
    @Operation(summary = "邀请群成员", description = "邀请用户加入已有群聊")
    public Mono<GroupTextResultVo> inviteMembersToGroup(@CurrentUserId Long uid, @RequestBody @Valid GroupInviteMembersDto request) {
        log.info("邀请群成员: event=business.group action=invite status=received groupId={} memberCount={}", request.getGroupId(), request.getMemberIds().size());
        request.setUserId(uid);
        return Mono.fromCallable(() -> groupService.inviteMembersToGroup(request)).subscribeOn(getScheduler());
    }

    @PostMapping("/member")
    @Operation(summary = "查询群成员", description = "获取群组的所有成员信息")
    public Mono<GroupMembersMapVo> getGroupMembers(@CurrentUserId Long uid,
            @RequestBody @Validated(ValidationGroups.Query.class) GroupDto request) {
        log.debug("查询群成员: event=business.group action=list-members status=received groupId={}", request.getGroupId());
        request.setUserId(uid);
        return Mono.fromCallable(() -> groupService.getGroupMembers(request)).subscribeOn(getScheduler());
    }

    @PostMapping("/approve")
    @Operation(summary = "审批群邀请", description = "接受或拒绝群聊邀请")
    public Mono<GroupTextResultVo> approveGroupInvite(@CurrentUserId Long uid,
            @RequestBody @Validated(ValidationGroups.Approve.class) GroupInviteDto request) {
        log.info("审批群邀请: event=business.group action=approve status=received groupId={} requestId={} approveStatus={}", request.getGroupId(), request.getRequestId(), request.getApproveStatus());
        request.setUserId(uid);
        return Mono.fromCallable(() -> groupService.approveGroupInvite(request)).subscribeOn(getScheduler());
    }

    @PostMapping("/invite/list")
    @Operation(summary = "群申请列表", description = "群主或管理员查询待处理/历史入群申请")
    public Mono<GroupInviteRequestListVo> listGroupInviteRequests(@CurrentUserId Long uid,
            @RequestBody @Validated(ValidationGroups.Query.class) GroupInviteListQueryDto request) {
        log.debug("查询群申请列表: event=business.group action=list-apply status=received groupId={} inviteStatus={}", request.getGroupId(), request.getInviteStatus());
        request.setUserId(uid);
        return Mono.fromCallable(() -> groupService.listGroupInviteRequests(request)).subscribeOn(getScheduler());
    }

    @PostMapping("/info")
    @Operation(summary = "查询群信息", description = "获取群组详细信息")
    public Mono<GroupDetailVo> groupInfo(@CurrentUserId Long uid,
            @RequestBody @Validated(ValidationGroups.Query.class) GroupDto request) {
        log.debug("查询群信息: event=business.group action=query status=received groupId={}", request.getGroupId());
        request.setUserId(uid);
        return Mono.fromCallable(() -> groupService.groupInfo(request)).subscribeOn(getScheduler());
    }

    @PostMapping("/update")
    @Operation(summary = "修改群信息", description = "修改群组基本信息")
    public Mono<BooleanResultVo> updateGroupInfo(@CurrentUserId Long uid,
            @RequestBody @Validated(ValidationGroups.Update.class) GroupDto request) {
        log.info("修改群信息: event=business.group action=update status=received groupId={}", request.getGroupId());
        request.setUserId(uid);
        return Mono.fromCallable(() -> groupService.updateGroupInfo(request)).subscribeOn(getScheduler());
    }

    @PostMapping("/quit")
    @Operation(summary = "退出群聊", description = "用户退出群聊（群主不可退出）")
    public Mono<Void> quit(@CurrentUserId Long uid, @RequestBody @Validated(ValidationGroups.Delete.class) GroupDto request) {
        log.info("退出群聊: event=business.group action=quit status=received groupId={}", request.getGroupId());
        request.setUserId(uid);
        return Mono.fromRunnable(() -> groupService.quitGroup(request)).subscribeOn(getScheduler()).then();
    }

    @PostMapping("/member/update")
    @Operation(summary = "修改我的群昵称/群备注",
            description = "任何成员都可改自己的群内昵称（公开，全群可见）与群备注（私有，仅自己可见）；"
                    + "字段不传表示不改，传空串表示清空。改群名称请用 /update（仅群主/管理员）")
    public Mono<BooleanResultVo> updateGroupMember(@CurrentUserId Long uid, @RequestBody @Valid GroupMemberDto request) {
        log.info("修改群昵称/备注: event=business.group action=update-member status=received groupId={}", request.getGroupId());
        request.setUserId(uid); // 只能改自己的群昵称/备注
        return Mono.fromCallable(() -> groupService.updateGroupMember(request)).subscribeOn(getScheduler());
    }

    @PostMapping("/member/kick")
    @Operation(summary = "踢出群成员", description = "群主或管理员可踢出普通成员")
    public Mono<Void> kickMember(@CurrentUserId Long uid, @RequestBody @Validated(ValidationGroups.KickMember.class) GroupMemberDto request) {
        log.info("踢出群成员: event=business.group action=kick status=received groupId={} targetUserId={}", request.getGroupId(), request.getTargetUserId());
        request.setUserId(uid); // 操作者恒为可信本人，杜绝冒充群主/管理员提权
        return Mono.fromRunnable(() -> groupService.kickMember(request)).subscribeOn(getScheduler()).then();
    }

    @PostMapping("/member/setAdmin")
    @Operation(summary = "设置/取消管理员", description = "群主可设置或取消成员的管理员身份")
    public Mono<Void> setAdmin(@CurrentUserId Long uid, @RequestBody @Validated(ValidationGroups.SetAdmin.class) GroupMemberDto request) {
        log.info("设置/取消管理员: event=business.group action=set-admin status=received groupId={} targetUserId={} role={}", request.getGroupId(), request.getTargetUserId(), request.getRole());
        request.setUserId(uid);
        return Mono.fromRunnable(() -> groupService.setAdmin(request)).subscribeOn(getScheduler()).then();
    }

    @PostMapping("/transferOwner")
    @Operation(summary = "移交群主", description = "群主可将群主身份移交给其他成员")
    public Mono<Void> transferOwner(@CurrentUserId Long uid,
            @RequestBody @Validated(ValidationGroups.TransferOwner.class) GroupMemberDto request) {
        log.info("移交群主: event=business.group action=transfer-owner status=received groupId={} targetUserId={}", request.getGroupId(), request.getTargetUserId());
        request.setUserId(uid);
        return Mono.fromRunnable(() -> groupService.transferOwner(request)).subscribeOn(getScheduler()).then();
    }

    @PostMapping("/setJoinMode")
    @Operation(summary = "设置群加入方式", description = "管理员可设置群的加入方式（禁止/审批/自由）")
    public Mono<Void> setJoinMode(@CurrentUserId Long uid, @RequestBody @Validated(ValidationGroups.SetJoinMode.class) GroupDto request) {
        log.info("设置群加入方式: event=business.group action=set-join-mode status=received groupId={}", request.getGroupId());
        request.setUserId(uid);
        return Mono.fromRunnable(() -> groupService.setJoinMode(request)).subscribeOn(getScheduler()).then();
    }

    @PostMapping("/member/mute")
    @Operation(summary = "禁言/取消禁言成员", description = "管理员可禁言或取消禁言普通成员")
    public Mono<Void> muteMember(@CurrentUserId Long uid, @RequestBody @Validated(ValidationGroups.MuteMember.class) GroupMemberDto request) {
        log.info("禁言/取消禁言成员: event=business.group action=mute-member status=received groupId={} targetUserId={} mute={}", request.getGroupId(), request.getTargetUserId(), request.getMute());
        request.setUserId(uid);
        return Mono.fromRunnable(() -> groupService.muteMember(request)).subscribeOn(getScheduler()).then();
    }

    @PostMapping("/muteAll")
    @Operation(summary = "全员禁言/取消全员禁言", description = "管理员可开启或关闭全员禁言")
    public Mono<Void> muteAll(@CurrentUserId Long uid, @RequestBody @Validated(ValidationGroups.MuteAll.class) GroupDto request) {
        log.info("全员禁言/取消全员禁言: event=business.group action=mute-all status=received groupId={}", request.getGroupId());
        request.setUserId(uid);
        return Mono.fromRunnable(() -> groupService.muteAll(request)).subscribeOn(getScheduler()).then();
    }

    @PostMapping("/dismiss")
    @Operation(summary = "解散群组", description = "群主可解散群组")
    public Mono<Void> dismissGroup(@CurrentUserId Long uid, @RequestBody @Validated(ValidationGroups.DismissGroup.class) GroupDto request) {
        log.info("解散群组: event=business.group action=dismiss status=received groupId={}", request.getGroupId());
        request.setUserId(uid);
        return Mono.fromRunnable(() -> groupService.dismissGroup(request)).subscribeOn(getScheduler()).then();
    }

    @PostMapping("/announcement")
    @Operation(summary = "设置群公告", description = "管理员可设置群公告")
    public Mono<Void> setAnnouncement(@CurrentUserId Long uid, @RequestBody @Validated(ValidationGroups.Update.class) GroupDto request) {
        log.info("设置群公告: event=business.group action=set-announcement status=received groupId={}", request.getGroupId());
        request.setUserId(uid);
        return Mono.fromRunnable(() -> groupService.setAnnouncement(request)).subscribeOn(getScheduler()).then();
    }
}
