package com.xy.lucky.system.function.risk.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.rpc.api.risk.RiskRpcService;
import com.xy.lucky.rpc.api.risk.dto.RiskCheckCommand;
import com.xy.lucky.rpc.api.risk.dto.RiskDecision;
import com.xy.lucky.rpc.api.risk.dto.RiskSnapshotView;
import com.xy.lucky.system.framework.auth.RequirePermission;
import com.xy.lucky.system.function.risk.convert.RiskAdminConvert;
import com.xy.lucky.system.function.risk.dto.*;
import com.xy.lucky.system.function.risk.service.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@Slf4j
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/{version}/im-admin/risk")
@Tag(name = "RiskAdmin", description = "登录风控、反刷、IP 与封禁后台管理")
@RequirePermission("im:risk")
public class RiskAdminController {
    private final RiskAdminService riskAdminService;
    private final RiskAssociationAdminService riskAssociationAdminService;
    private final RiskDashboardService riskDashboardService;
    private final RiskEventAdminService riskEventAdminService;
    private final RiskWorkflowAdminService riskWorkflowAdminService;
    private final RiskAdminConvert riskAdminConvert;

    @DubboReference(check = false, timeout = 500, retries = 0)
    private RiskRpcService riskRpcService;

    @GetMapping("/dashboard")
    @Operation(summary = "风控运营总览")
    public RiskDashboardVo dashboard() {
        return riskDashboardService.overview();
    }

    @PostMapping("/cases/page")
    @Operation(summary = "举报案件分页")
    public Page<RiskAdminVo.Case> pageCases(@Valid @RequestBody RiskWorkflowQuery query) {
        return riskAdminConvert.toCasePage(riskWorkflowAdminService.pageCases(query));
    }

    @PutMapping("/cases/handle")
    @Operation(summary = "认领、结案与一体化处置")
    public Boolean handleCase(@Valid @RequestBody RiskAdminRequest.HandleCase request) {
        boolean handled = riskWorkflowAdminService.handleCase(request);
        // 结案可能已创建处罚，加速刷新决策引擎快照使处置即时生效；周期刷新仍是最终兜底。
        if (handled && "RESOLVED".equalsIgnoreCase(request.status())) {
            reloadAfterCommit();
        }
        return handled;
    }

    @PostMapping("/reports/page")
    @Operation(summary = "用户举报分页")
    public Page<RiskAdminVo.Report> pageReports(@Valid @RequestBody RiskWorkflowQuery query) {
        return riskAdminConvert.toReportPage(riskWorkflowAdminService.pageReports(query));
    }

    @GetMapping("/reports/{reportId}/evidence")
    @Operation(summary = "读取不可变举报证据")
    public RiskAdminVo.Evidence evidence(@PathVariable @NotNull Long reportId) {
        return riskAdminConvert.toVo(riskWorkflowAdminService.evidence(reportId));
    }

    @PostMapping("/appeals/page")
    @Operation(summary = "处罚申诉分页")
    public Page<RiskAdminVo.Appeal> pageAppeals(@Valid @RequestBody RiskWorkflowQuery query) {
        return riskAdminConvert.toAppealPage(riskWorkflowAdminService.pageAppeals(query));
    }

    @PutMapping("/appeals/review")
    @Operation(summary = "复核处罚申诉")
    public Boolean reviewAppeal(@Valid @RequestBody RiskAdminRequest.ReviewAppeal request) {
        boolean reviewed = riskWorkflowAdminService.reviewAppeal(request);
        if (reviewed) {
            reloadAfterCommit();
        }
        return reviewed;
    }

    @PostMapping("/events/page")
    @Operation(summary = "在线风控决策事件分页")
    public Page<RiskAdminVo.Event> pageEvents(@Valid @RequestBody RiskQuery query) {
        return riskAdminConvert.toEventPage(riskEventAdminService.page(query));
    }

    @GetMapping("/runtime/snapshot")
    @Operation(summary = "风控运行时快照")
    public RiskSnapshotView runtimeSnapshot() {
        return riskRpcService.snapshot();
    }

    @PostMapping("/runtime/reload")
    @Operation(summary = "立即重载风控规则")
    public RiskSnapshotView reloadRuntime() {
        log.info("重载风控规则: event=system.risk action=reload status=received");
        return riskRpcService.reload();
    }

    @PostMapping("/simulate")
    @Operation(summary = "模拟风控决策", description = "使用真实规则和独立事件 ID 执行，计入频控计数与审计")
    public RiskDecision simulate(@Valid @RequestBody RiskCheckCommand command) {
        return riskRpcService.check(command);
    }

    @PostMapping("/profiles/page")
    @Operation(summary = "风险画像分页")
    public Page<RiskAdminVo.Profile> pageProfiles(@Valid @RequestBody RiskQuery query) {
        return riskAdminConvert.toProfilePage(riskAdminService.pageProfiles(query));
    }

    @PostMapping("/associations/page")
    @Operation(summary = "风险关联网络分页")
    public Page<RiskAdminVo.Association> pageAssociations(@Valid @RequestBody RiskQuery query) {
        return riskAdminConvert.toAssociationPage(riskAssociationAdminService.page(query));
    }

    @PutMapping("/profiles")
    @Operation(summary = "保存账号、设备、IP 或群风险画像")
    public Boolean saveProfile(@Valid @RequestBody RiskAdminRequest.SaveProfile request) {
        boolean saved = riskAdminService.saveProfile(riskAdminConvert.toPo(request));
        if (saved) {
            reloadAfterCommit();
        }
        return saved;
    }

    @PostMapping("/feature-rules/page")
    @Operation(summary = "结构化特征规则分页")
    public Page<RiskAdminVo.FeatureRule> pageFeatureRules(@Valid @RequestBody RiskQuery query) {
        return riskAdminConvert.toFeatureRulePage(riskAdminService.pageFeatureRules(query));
    }

    @PutMapping("/feature-rules")
    @Operation(summary = "保存结构化特征规则")
    public Boolean saveFeatureRule(@Valid @RequestBody RiskAdminRequest.SaveFeatureRule request) {
        boolean saved = riskAdminService.saveFeatureRule(riskAdminConvert.toPo(request));
        if (saved) {
            reloadAfterCommit();
        }
        return saved;
    }

    @PostMapping("/punishments/page")
    @Operation(summary = "分级处罚分页")
    public Page<RiskAdminVo.Punishment> pagePunishments(@Valid @RequestBody RiskQuery query) {
        return riskAdminConvert.toPunishmentPage(riskAdminService.pagePunishments(query));
    }

    @PutMapping("/punishments")
    @Operation(summary = "保存分级处罚")
    public Boolean savePunishment(@Valid @RequestBody RiskAdminRequest.SavePunishment request) {
        boolean saved = riskAdminService.savePunishment(riskAdminConvert.toPo(request));
        if (saved) {
            reloadAfterCommit();
        }
        return saved;
    }

    @PostMapping("/login-rules/page")
    public Page<RiskAdminVo.LoginRule> pageLoginRules(@Valid @RequestBody RiskQuery query) {
        log.debug("分页查询登录风控规则: event=system.risk action=list-login-rule status=received pageNum={} pageSize={}", query.pageNum(), query.pageSize());
        return riskAdminConvert.toLoginRulePage(riskAdminService.pageLoginRules(query));
    }
    @PutMapping("/login-rules")
    public Boolean saveLoginRule(@Valid @RequestBody RiskAdminRequest.SaveLoginRule request) {
        log.info("保存登录风控规则: event=system.risk action=save-login-rule status=received id={} ruleStatus={}", request.id(), request.status());
        return reloadIfSaved(riskAdminService.saveLoginRule(riskAdminConvert.toPo(request)));
    }
    @DeleteMapping("/login-rules/{id}")
    @Operation(summary = "删除登录风控规则")
    public Boolean deleteLoginRule(@PathVariable @NotNull Long id) {
        log.info("删除登录风控规则: event=system.risk action=delete-login-rule status=received id={}", id);
        return reloadIfSaved(riskAdminService.deleteLoginRule(id));
    }
    @PostMapping("/login-rules/batch-delete")
    @Operation(summary = "批量删除登录风控规则")
    public Boolean batchDeleteLoginRules(@Valid @RequestBody RiskAdminRequest.BatchDelete request) {
        log.info("批量删除登录风控规则: event=system.risk action=delete-login-rule status=received count={}", request.ids() == null ? 0 : request.ids().size());
        return reloadIfSaved(riskAdminService.deleteLoginRules(request.ids()));
    }

    @PostMapping("/rate-limit-rules/page")
    public Page<RiskAdminVo.RateLimitRule> pageRateLimitRules(@Valid @RequestBody RiskQuery query) {
        log.debug("分页查询限流规则: event=system.risk action=list-rate-limit-rule status=received pageNum={} pageSize={}", query.pageNum(), query.pageSize());
        return riskAdminConvert.toRateLimitRulePage(riskAdminService.pageRateLimitRules(query));
    }
    @PutMapping("/rate-limit-rules")
    public Boolean saveRateLimitRule(@Valid @RequestBody RiskAdminRequest.SaveRateLimitRule request) {
        log.info("保存限流规则: event=system.risk action=save-rate-limit-rule status=received id={} ruleStatus={}", request.id(), request.status());
        return reloadIfSaved(riskAdminService.saveRateLimitRule(riskAdminConvert.toPo(request)));
    }
    @DeleteMapping("/rate-limit-rules/{id}")
    @Operation(summary = "删除反刷限流规则")
    public Boolean deleteRateLimitRule(@PathVariable @NotNull Long id) {
        log.info("删除限流规则: event=system.risk action=delete-rate-limit-rule status=received id={}", id);
        return reloadIfSaved(riskAdminService.deleteRateLimitRule(id));
    }
    @PostMapping("/rate-limit-rules/batch-delete")
    @Operation(summary = "批量删除反刷限流规则")
    public Boolean batchDeleteRateLimitRules(@Valid @RequestBody RiskAdminRequest.BatchDelete request) {
        log.info("批量删除限流规则: event=system.risk action=delete-rate-limit-rule status=received count={}", request.ids() == null ? 0 : request.ids().size());
        return reloadIfSaved(riskAdminService.deleteRateLimitRules(request.ids()));
    }

    @PostMapping("/ip-rules/page")
    public Page<RiskAdminVo.IpRule> pageIpRules(@Valid @RequestBody RiskQuery query) {
        log.debug("分页查询 IP 风控规则: event=system.risk action=list-ip-rule status=received pageNum={} pageSize={}", query.pageNum(), query.pageSize());
        return riskAdminConvert.toIpRulePage(riskAdminService.pageIpRules(query));
    }
    @PutMapping("/ip-rules")
    public Boolean saveIpRule(@Valid @RequestBody RiskAdminRequest.SaveIpRule request) {
        log.info("保存 IP 风控规则: event=system.risk action=save-ip-rule status=received id={} ruleStatus={}", request.id(), request.status());
        return reloadIfSaved(riskAdminService.saveIpRule(riskAdminConvert.toPo(request)));
    }
    @DeleteMapping("/ip-rules/{id}")
    @Operation(summary = "删除 IP 风控规则")
    public Boolean deleteIpRule(@PathVariable @NotNull Long id) {
        log.info("删除 IP 风控规则: event=system.risk action=delete-ip-rule status=received id={}", id);
        return reloadIfSaved(riskAdminService.deleteIpRule(id));
    }
    @PostMapping("/ip-rules/batch-delete")
    @Operation(summary = "批量删除 IP 风控规则")
    public Boolean batchDeleteIpRules(@Valid @RequestBody RiskAdminRequest.BatchDelete request) {
        log.info("批量删除 IP 风控规则: event=system.risk action=delete-ip-rule status=received count={}", request.ids() == null ? 0 : request.ids().size());
        return reloadIfSaved(riskAdminService.deleteIpRules(request.ids()));
    }

    @PostMapping("/user-bans/page")
    public Page<RiskAdminVo.UserBan> pageUserBans(@Valid @RequestBody RiskQuery query) {
        log.debug("分页查询用户封禁: event=system.risk action=list-user-ban status=received pageNum={} pageSize={}", query.pageNum(), query.pageSize());
        return riskAdminConvert.toUserBanPage(riskAdminService.pageUserBans(query));
    }
    @PutMapping("/user-bans")
    public Boolean saveUserBan(@Valid @RequestBody RiskAdminRequest.SaveUserBan request) {
        log.info("保存用户封禁: event=system.risk action=save-user-ban status=received id={} userId={} banStatus={}", request.id(), request.userId(), request.status());
        return reloadIfSaved(riskAdminService.saveUserBan(riskAdminConvert.toPo(request)));
    }
    @DeleteMapping("/user-bans/{id}")
    @Operation(summary = "删除用户封禁记录")
    public Boolean deleteUserBan(@PathVariable @NotNull Long id) {
        log.info("删除用户封禁记录: event=system.risk action=delete-user-ban status=received id={}", id);
        return reloadIfSaved(riskAdminService.deleteUserBan(id));
    }
    @PostMapping("/user-bans/batch-delete")
    @Operation(summary = "批量删除用户封禁记录")
    public Boolean batchDeleteUserBans(@Valid @RequestBody RiskAdminRequest.BatchDelete request) {
        log.info("批量删除用户封禁记录: event=system.risk action=delete-user-ban status=received count={}", request.ids() == null ? 0 : request.ids().size());
        return reloadIfSaved(riskAdminService.deleteUserBans(request.ids()));
    }

    private Boolean reloadIfSaved(boolean saved) {
        if (saved) {
            reloadAfterCommit();
        }
        return saved;
    }

    /**
     * 保存事务已经提交，远程加速刷新失败不能把成功写入伪装成失败；各实例的周期快照刷新仍会最终收敛。
     */
    private void reloadAfterCommit() {
        try {
            riskRpcService.reload();
        } catch (RuntimeException exception) {
            log.warn("风控规则已保存，远程快照加速刷新失败，将由周期刷新收敛: reason={}", exception.getMessage());
        }
    }
}
