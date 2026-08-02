package com.xy.lucky.system.function.group.controller;

import com.xy.lucky.system.framework.auth.RequirePermission;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.framework.common.dto.AdminStatusRequest;
import com.xy.lucky.system.framework.common.dto.LookupOption;
import com.xy.lucky.system.function.group.convert.GroupAdminConvert;
import com.xy.lucky.system.function.group.dto.GroupAdminRequest;
import com.xy.lucky.system.function.group.dto.GroupAdminVo;
import com.xy.lucky.system.function.group.dto.GroupDetailVo;
import com.xy.lucky.system.function.group.dto.GroupForbidQuery;
import com.xy.lucky.system.function.group.dto.GroupMemberLogQuery;
import com.xy.lucky.system.function.group.dto.GroupMemberPolicyQuery;
import com.xy.lucky.system.function.group.dto.GroupMemberQuery;
import com.xy.lucky.system.function.group.dto.GroupQuery;
import com.xy.lucky.system.function.group.dto.GroupRequestQuery;
import com.xy.lucky.system.function.group.service.ImGroupAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Slf4j
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/{version}/im-admin/groups")
@Tag(name = "ImGroupAdmin", description = "群、群成员、入群申请与群公告后台管理")
@RequirePermission("im:group")
public class ImGroupAdminController {

    private final ImGroupAdminService groupAdminService;
    private final GroupAdminConvert groupAdminConvert;

    @PostMapping("/page")
    @Operation(summary = "分页查询群")
    public Page<GroupAdminVo.Group> pageGroups(@Valid @RequestBody GroupQuery query) {
        log.debug("分页查询群: event=system.group action=list status=received pageNum={} pageSize={}", query.pageNum(), query.pageSize());
        return groupAdminConvert.toGroupPage(groupAdminService.pageGroups(query));
    }

    @GetMapping("/options")
    @Operation(summary = "搜索群下拉选项")
    public List<LookupOption> options(@RequestParam(required = false) String keyword) {
        log.debug("搜索群下拉选项: event=system.group action=options status=received keywordLen={}", keyword == null ? 0 : keyword.length());
        return groupAdminService.lookupGroups(keyword);
    }

    @GetMapping("/{groupId}")
    @Operation(summary = "查询群详情")
    public GroupDetailVo detail(@PathVariable @NotNull @Positive Long groupId) {
        log.debug("查询群详情: event=system.group action=query status=received groupId={}", groupId);
        return groupAdminService.detail(groupId);
    }

    @PutMapping
    @Operation(summary = "创建或更新群基础信息")
    public Boolean saveGroup(@Valid @RequestBody GroupAdminRequest.SaveGroup request) {
        log.info("创建或更新群基础信息: event=system.group action=save status=received groupId={}", request.groupId());
        return groupAdminService.saveGroup(groupAdminConvert.toPo(request));
    }

    @PutMapping("/status")
    @Operation(summary = "封禁、恢复或删除群")
    public Boolean updateStatus(@Valid @RequestBody AdminStatusRequest request) {
        log.info("封禁、恢复或删除群: event=system.group action=update-status status=received groupId={} groupStatus={}", request.id(), request.status());
        return groupAdminService.updateGroupStatus(request);
    }

    @PutMapping("/profile")
    @Operation(summary = "更新群扩展资料")
    public Boolean saveGroupProfile(@Valid @RequestBody GroupAdminRequest.SaveProfile request) {
        log.info("更新群扩展资料: event=system.group action=save-profile status=received groupId={}", request.groupId());
        return groupAdminService.saveGroupProfile(groupAdminConvert.toPo(request));
    }

    @PostMapping("/members/page")
    @Operation(summary = "分页查询群成员")
    public Page<GroupAdminVo.Member> pageMembers(@Valid @RequestBody GroupMemberQuery query) {
        log.debug("分页查询群成员: event=system.group action=list-member status=received pageNum={} pageSize={}", query.pageNum(), query.pageSize());
        return groupAdminConvert.toMemberPage(groupAdminService.pageMembers(query));
    }

    @PutMapping("/members")
    @Operation(summary = "新增或更新群成员")
    public Boolean saveMember(@Valid @RequestBody GroupAdminRequest.SaveMember request) {
        log.info("新增或更新群成员: event=system.group action=save-member status=received groupId={} userId={}", request.groupId(), request.userId());
        return groupAdminService.saveMember(groupAdminConvert.toPo(request));
    }

    @PutMapping("/members/status")
    @Operation(summary = "禁言、封禁、踢出或恢复群成员")
    public Boolean updateMemberStatus(@Valid @RequestBody AdminStatusRequest request) {
        log.info("变更群成员状态: event=system.group action=update-member-status status=received id={} memberStatus={}", request.id(), request.status());
        return groupAdminService.updateMemberStatus(request);
    }

    @PostMapping("/requests/page")
    @Operation(summary = "分页查询入群申请")
    public Page<GroupAdminVo.Request> pageGroupRequests(@Valid @RequestBody GroupRequestQuery query) {
        log.debug("分页查询入群申请: event=system.group action=list-request status=received pageNum={} pageSize={}", query.pageNum(), query.pageSize());
        return groupAdminConvert.toRequestPage(groupAdminService.pageGroupRequests(query));
    }

    @PutMapping("/requests/handle")
    @Operation(summary = "后台处理入群申请")
    public Boolean handleGroupRequest(@Valid @RequestBody AdminStatusRequest request) {
        log.info("后台处理入群申请: event=system.group action=handle-request status=received id={} handleStatus={}", request.id(), request.status());
        return groupAdminService.handleGroupRequest(request);
    }

    @PostMapping("/notices/page")
    @Operation(summary = "分页查询群公告")
    public Page<GroupAdminVo.Notice> pageGroupNotices(@Valid @RequestBody GroupRequestQuery query) {
        log.debug("分页查询群公告: event=system.group action=list-notice status=received pageNum={} pageSize={}", query.pageNum(), query.pageSize());
        return groupAdminConvert.toNoticePage(groupAdminService.pageGroupNotices(query));
    }

    @PutMapping("/notices")
    @Operation(summary = "创建或更新群公告")
    public Boolean saveGroupNotice(@Valid @RequestBody GroupAdminRequest.SaveNotice request) {
        log.info("创建或更新群公告: event=system.group action=save-notice status=received id={} groupId={}", request.id(), request.groupId());
        return groupAdminService.saveGroupNotice(groupAdminConvert.toPo(request));
    }

    @DeleteMapping("/notices/{id}")
    @Operation(summary = "删除群公告")
    public Boolean deleteGroupNotice(@PathVariable @NotNull Long id) {
        log.info("删除群公告: event=system.group action=delete-notice status=received id={}", id);
        return groupAdminService.deleteGroupNotice(id);
    }

    @PostMapping("/notices/batch-delete")
    @Operation(summary = "批量删除群公告")
    public Boolean batchDeleteGroupNotices(@Valid @RequestBody GroupAdminRequest.BatchDelete request) {
        log.info("批量删除群公告: event=system.group action=delete-notice status=received count={}", request.ids() == null ? 0 : request.ids().size());
        return groupAdminService.deleteGroupNotices(request.ids());
    }

    @PostMapping("/forbids/page")
    @Operation(summary = "分页查询群禁言记录")
    public Page<GroupAdminVo.Forbid> pageForbids(@Valid @RequestBody GroupForbidQuery query) {
        log.debug("分页查询群禁言记录: event=system.group action=list-forbid status=received pageNum={} pageSize={}", query.pageNum(), query.pageSize());
        return groupAdminConvert.toForbidPage(groupAdminService.pageForbids(query));
    }

    @PutMapping("/forbids")
    @Operation(summary = "新增或更新群禁言记录")
    public Boolean saveForbid(@Valid @RequestBody GroupAdminRequest.SaveForbid request) {
        log.info("新增或更新群禁言记录: event=system.group action=save-forbid status=received id={} groupId={} forbidId={}", request.id(), request.groupId(), request.forbidId());
        return groupAdminService.saveForbid(groupAdminConvert.toPo(request));
    }

    @DeleteMapping("/forbids/{id}")
    @Operation(summary = "解除群禁言")
    public Boolean deleteForbid(@PathVariable @NotNull Long id) {
        log.info("解除群禁言: event=system.group action=delete-forbid status=received id={}", id);
        return groupAdminService.deleteForbid(id);
    }

    @PostMapping("/forbids/batch-delete")
    @Operation(summary = "批量删除群禁言记录")
    public Boolean batchDeleteForbids(@Valid @RequestBody GroupAdminRequest.BatchDelete request) {
        log.info("批量删除群禁言记录: event=system.group action=delete-forbid status=received count={}", request.ids() == null ? 0 : request.ids().size());
        return groupAdminService.deleteForbids(request.ids());
    }

    @PostMapping("/member-logs/page")
    @Operation(summary = "分页查询群成员变更日志")
    public Page<GroupAdminVo.MemberLog> pageMemberLogs(@Valid @RequestBody GroupMemberLogQuery query) {
        log.debug("分页查询群成员变更日志: event=system.group action=list-member-log status=received pageNum={} pageSize={}", query.pageNum(), query.pageSize());
        return groupAdminConvert.toMemberLogPage(groupAdminService.pageMemberLogs(query));
    }

    @PostMapping("/member-logs/batch-delete")
    @Operation(summary = "批量删除群成员日志")
    public Boolean batchDeleteMemberLogs(@Valid @RequestBody GroupAdminRequest.BatchDelete request) {
        log.info("批量删除群成员日志: event=system.group action=delete-member-log status=received count={}", request.ids() == null ? 0 : request.ids().size());
        return groupAdminService.deleteMemberLogs(request.ids());
    }

    @PostMapping("/member-policies/page")
    @Operation(summary = "分页查询群成员策略")
    public Page<GroupAdminVo.MemberPolicy> pageMemberPolicies(@Valid @RequestBody GroupMemberPolicyQuery query) {
        log.debug("分页查询群成员策略: event=system.group action=list-member-policy status=received pageNum={} pageSize={}", query.pageNum(), query.pageSize());
        return groupAdminConvert.toMemberPolicyPage(groupAdminService.pageMemberPolicies(query));
    }

    @PutMapping("/member-policies")
    @Operation(summary = "新增或更新群成员策略")
    public Boolean saveMemberPolicy(@Valid @RequestBody GroupAdminRequest.SaveMemberPolicy request) {
        log.info("新增或更新群成员策略: event=system.group action=save-member-policy status=received groupId={} userId={}", request.groupId(), request.userId());
        return groupAdminService.saveMemberPolicy(groupAdminConvert.toPo(request));
    }

    @DeleteMapping("/member-policies/{id}")
    @Operation(summary = "删除群成员策略")
    public Boolean deleteMemberPolicy(@PathVariable @NotNull Long id) {
        log.info("删除群成员策略: event=system.group action=delete-member-policy status=received id={}", id);
        return groupAdminService.deleteMemberPolicy(id);
    }

    @PostMapping("/member-policies/batch-delete")
    @Operation(summary = "批量删除群成员策略")
    public Boolean batchDeleteMemberPolicies(@Valid @RequestBody GroupAdminRequest.BatchDelete request) {
        log.info("批量删除群成员策略: event=system.group action=delete-member-policy status=received count={}", request.ids() == null ? 0 : request.ids().size());
        return groupAdminService.deleteMemberPolicies(request.ids());
    }
}
