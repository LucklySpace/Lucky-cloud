package com.xy.lucky.business.controller;

import com.xy.lucky.business.api.dto.group.GroupCommandDto;
import com.xy.lucky.business.api.dto.group.GroupInviteCommandDto;
import com.xy.lucky.business.api.dto.group.GroupMemberCommandDto;
import com.xy.lucky.business.api.vo.common.BooleanResultVo;
import com.xy.lucky.business.api.vo.group.GroupDetailVo;
import com.xy.lucky.business.api.vo.group.GroupMembersMapVo;
import com.xy.lucky.business.api.vo.group.GroupTextResultVo;
import com.xy.lucky.business.api.mapper.GroupApiMapper;
import com.xy.lucky.business.domain.dto.validation.ValidationGroups;
import com.xy.lucky.business.service.GroupService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Parameters;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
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

/**
 * 群组控制器：入参/出参使用 API DTO，内部委托 {@link GroupService}。
 */
@Slf4j
@Validated
@RestController
@RequestMapping({"/api/group", "/api/{version}/group"})
@Tag(name = "group", description = "群聊")
public class GroupController {

    @Resource
    private GroupService groupService;

    @Resource
    private GroupApiMapper groupApiMapper;

    @Resource
    @Qualifier("virtualThreadExecutor")
    private Executor virtualThreadExecutor;

    private Scheduler getScheduler() {
        return Schedulers.fromExecutor(virtualThreadExecutor);
    }

    @PostMapping("/invite")
    @Operation(summary = "群邀请", description = "创建群聊或邀请用户入群")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "操作成功",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = GroupTextResultVo.class)))
    })
    @Parameters({
            @Parameter(name = "body", description = "邀请信息", required = true, in = ParameterIn.DEFAULT)
    })
    public Mono<GroupTextResultVo> inviteGroup(@RequestBody @Valid GroupInviteCommandDto request) {
        return Mono.fromCallable(() ->
                        groupApiMapper.toTextResult(groupService.inviteGroup(groupApiMapper.toGroupInviteDto(request))))
                .subscribeOn(getScheduler());
    }

    @PostMapping("/member")
    @Operation(summary = "查询群成员", description = "获取群组的所有成员信息")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "查询成功",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = GroupMembersMapVo.class)))
    })
    @Parameters({
            @Parameter(name = "body", description = "群组信息", required = true, in = ParameterIn.DEFAULT)
    })
    public Mono<GroupMembersMapVo> getGroupMembers(
            @RequestBody @Validated(ValidationGroups.Query.class) GroupCommandDto request) {
        return Mono.fromCallable(() ->
                        groupApiMapper.toMembersMapResponse(groupService.getGroupMembers(groupApiMapper.toGroupDto(request))))
                .subscribeOn(getScheduler());
    }

    @PostMapping("/approve")
    @Operation(summary = "审批群邀请", description = "接受或拒绝群聊邀请")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "操作成功",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = GroupTextResultVo.class)))
    })
    @Parameters({
            @Parameter(name = "body", description = "审批信息", required = true, in = ParameterIn.DEFAULT)
    })
    public Mono<GroupTextResultVo> approveGroupInvite(
            @RequestBody @Validated(ValidationGroups.Approve.class) GroupInviteCommandDto request) {
        return Mono.fromCallable(() ->
                        groupApiMapper.toTextResult(groupService.approveGroupInvite(groupApiMapper.toGroupInviteDto(request))))
                .subscribeOn(getScheduler());
    }

    @PostMapping("/info")
    @Operation(summary = "查询群信息", description = "获取群组详细信息")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "查询成功",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = GroupDetailVo.class)))
    })
    @Parameters({
            @Parameter(name = "body", description = "群组信息", required = true, in = ParameterIn.DEFAULT)
    })
    public Mono<GroupDetailVo> groupInfo(
            @RequestBody @Validated(ValidationGroups.Query.class) GroupCommandDto request) {
        return Mono.fromCallable(() ->
                        groupApiMapper.toDetailResponse(groupService.groupInfo(groupApiMapper.toGroupDto(request))))
                .subscribeOn(getScheduler());
    }

    @PostMapping("/update")
    @Operation(summary = "修改群信息", description = "修改群组基本信息")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "操作成功",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = BooleanResultVo.class)))
    })
    @Parameters({
            @Parameter(name = "body", description = "群组信息", required = true, in = ParameterIn.DEFAULT)
    })
    public Mono<BooleanResultVo> updateGroupInfo(
            @RequestBody @Validated(ValidationGroups.Update.class) GroupCommandDto request) {
        return Mono.fromCallable(() ->
                        groupApiMapper.toBooleanResult(groupService.updateGroupInfo(groupApiMapper.toGroupDto(request))))
                .subscribeOn(getScheduler());
    }

    @PostMapping("/quit")
    @Operation(summary = "退出群聊", description = "用户退出群聊（群主不可退出）")
    @Parameters({
            @Parameter(name = "body", description = "群组信息", required = true, in = ParameterIn.DEFAULT)
    })
    public Mono<Void> quit(@RequestBody @Validated(ValidationGroups.Delete.class) GroupCommandDto request) {
        return Mono.fromRunnable(() -> groupService.quitGroup(groupApiMapper.toGroupDto(request)))
                .subscribeOn(getScheduler())
                .then();
    }

    @PostMapping("/member/update")
    @Operation(summary = "修改群成员信息", description = "修改群成员的群昵称和备注")
    @Parameters({
            @Parameter(name = "body", description = "群成员信息", required = true, in = ParameterIn.DEFAULT)
    })
    public Mono<BooleanResultVo> updateGroupMember(@RequestBody @Valid GroupMemberCommandDto request) {
        return Mono.fromCallable(() ->
                        groupApiMapper.toBooleanResult(groupService.updateGroupMember(groupApiMapper.toGroupMemberDto(request))))
                .subscribeOn(getScheduler());
    }

    @PostMapping("/member/kick")
    @Operation(summary = "踢出群成员", description = "群主或管理员可踢出普通成员")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "操作成功")
    })
    public Mono<Void> kickMember(@RequestBody @Validated(ValidationGroups.KickMember.class) GroupMemberCommandDto request) {
        return Mono.fromRunnable(() -> groupService.kickMember(groupApiMapper.toGroupMemberDto(request)))
                .subscribeOn(getScheduler())
                .then();
    }

    @PostMapping("/member/setAdmin")
    @Operation(summary = "设置/取消管理员", description = "群主可设置或取消成员的管理员身份")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "操作成功")
    })
    public Mono<Void> setAdmin(@RequestBody @Validated(ValidationGroups.SetAdmin.class) GroupMemberCommandDto request) {
        return Mono.fromRunnable(() -> groupService.setAdmin(groupApiMapper.toGroupMemberDto(request)))
                .subscribeOn(getScheduler())
                .then();
    }

    @PostMapping("/transferOwner")
    @Operation(summary = "移交群主", description = "群主可将群主身份移交给其他成员")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "操作成功")
    })
    public Mono<Void> transferOwner(
            @RequestBody @Validated(ValidationGroups.TransferOwner.class) GroupMemberCommandDto request) {
        return Mono.fromRunnable(() -> groupService.transferOwner(groupApiMapper.toGroupMemberDto(request)))
                .subscribeOn(getScheduler())
                .then();
    }

    @PostMapping("/setJoinMode")
    @Operation(summary = "设置群加入方式", description = "管理员可设置群的加入方式（禁止/审批/自由）")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "操作成功")
    })
    public Mono<Void> setJoinMode(@RequestBody @Validated(ValidationGroups.SetJoinMode.class) GroupCommandDto request) {
        return Mono.fromRunnable(() -> groupService.setJoinMode(groupApiMapper.toGroupDto(request)))
                .subscribeOn(getScheduler())
                .then();
    }

    @PostMapping("/member/mute")
    @Operation(summary = "禁言/取消禁言成员", description = "管理员可禁言或取消禁言普通成员")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "操作成功")
    })
    public Mono<Void> muteMember(@RequestBody @Validated(ValidationGroups.MuteMember.class) GroupMemberCommandDto request) {
        return Mono.fromRunnable(() -> groupService.muteMember(groupApiMapper.toGroupMemberDto(request)))
                .subscribeOn(getScheduler())
                .then();
    }

    @PostMapping("/muteAll")
    @Operation(summary = "全员禁言/取消全员禁言", description = "管理员可开启或关闭全员禁言")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "操作成功")
    })
    public Mono<Void> muteAll(@RequestBody @Validated(ValidationGroups.MuteAll.class) GroupCommandDto request) {
        return Mono.fromRunnable(() -> groupService.muteAll(groupApiMapper.toGroupDto(request)))
                .subscribeOn(getScheduler())
                .then();
    }

    @PostMapping("/dismiss")
    @Operation(summary = "解散群组", description = "群主可解散群组")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "操作成功")
    })
    public Mono<Void> dismissGroup(@RequestBody @Validated(ValidationGroups.DismissGroup.class) GroupCommandDto request) {
        return Mono.fromRunnable(() -> groupService.dismissGroup(groupApiMapper.toGroupDto(request)))
                .subscribeOn(getScheduler())
                .then();
    }

    @PostMapping("/announcement")
    @Operation(summary = "设置群公告", description = "管理员可设置群公告")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "操作成功")
    })
    public Mono<Void> setAnnouncement(@RequestBody @Validated(ValidationGroups.Update.class) GroupCommandDto request) {
        return Mono.fromRunnable(() -> groupService.setAnnouncement(groupApiMapper.toGroupDto(request)))
                .subscribeOn(getScheduler())
                .then();
    }
}
