package com.xy.lucky.system.function.risk.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.framework.auth.RequirePermission;
import com.xy.lucky.system.function.risk.convert.RiskAdminConvert;
import com.xy.lucky.system.function.risk.dto.RiskAdminRequest;
import com.xy.lucky.system.function.risk.dto.RiskAdminVo;
import com.xy.lucky.system.function.risk.dto.RiskQuery;
import com.xy.lucky.system.function.risk.service.RiskAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/{version}/im-admin/risk")
@Tag(name = "RiskAdmin", description = "登录风控、反刷、IP 与封禁后台管理")
@RequirePermission("im:risk")
public class RiskAdminController {
    private final RiskAdminService riskAdminService;
    private final RiskAdminConvert riskAdminConvert;

    @PostMapping("/login-rules/page")
    public Page<RiskAdminVo.LoginRule> pageLoginRules(@Valid @RequestBody RiskQuery query) {
        log.debug("分页查询登录风控规则: event=system.risk action=list-login-rule status=received pageNum={} pageSize={}", query.pageNum(), query.pageSize());
        return riskAdminConvert.toLoginRulePage(riskAdminService.pageLoginRules(query));
    }
    @PutMapping("/login-rules")
    public Boolean saveLoginRule(@RequestBody RiskAdminRequest.SaveLoginRule request) {
        log.info("保存登录风控规则: event=system.risk action=save-login-rule status=received id={} ruleStatus={}", request.id(), request.status());
        return riskAdminService.saveLoginRule(riskAdminConvert.toPo(request));
    }
    @DeleteMapping("/login-rules/{id}")
    @Operation(summary = "删除登录风控规则")
    public Boolean deleteLoginRule(@PathVariable @NotNull Long id) {
        log.info("删除登录风控规则: event=system.risk action=delete-login-rule status=received id={}", id);
        return riskAdminService.deleteLoginRule(id);
    }
    @PostMapping("/login-rules/batch-delete")
    @Operation(summary = "批量删除登录风控规则")
    public Boolean batchDeleteLoginRules(@Valid @RequestBody RiskAdminRequest.BatchDelete request) {
        log.info("批量删除登录风控规则: event=system.risk action=delete-login-rule status=received count={}", request.ids() == null ? 0 : request.ids().size());
        return riskAdminService.deleteLoginRules(request.ids());
    }

    @PostMapping("/rate-limit-rules/page")
    public Page<RiskAdminVo.RateLimitRule> pageRateLimitRules(@Valid @RequestBody RiskQuery query) {
        log.debug("分页查询限流规则: event=system.risk action=list-rate-limit-rule status=received pageNum={} pageSize={}", query.pageNum(), query.pageSize());
        return riskAdminConvert.toRateLimitRulePage(riskAdminService.pageRateLimitRules(query));
    }
    @PutMapping("/rate-limit-rules")
    public Boolean saveRateLimitRule(@RequestBody RiskAdminRequest.SaveRateLimitRule request) {
        log.info("保存限流规则: event=system.risk action=save-rate-limit-rule status=received id={} ruleStatus={}", request.id(), request.status());
        return riskAdminService.saveRateLimitRule(riskAdminConvert.toPo(request));
    }
    @DeleteMapping("/rate-limit-rules/{id}")
    @Operation(summary = "删除反刷限流规则")
    public Boolean deleteRateLimitRule(@PathVariable @NotNull Long id) {
        log.info("删除限流规则: event=system.risk action=delete-rate-limit-rule status=received id={}", id);
        return riskAdminService.deleteRateLimitRule(id);
    }
    @PostMapping("/rate-limit-rules/batch-delete")
    @Operation(summary = "批量删除反刷限流规则")
    public Boolean batchDeleteRateLimitRules(@Valid @RequestBody RiskAdminRequest.BatchDelete request) {
        log.info("批量删除限流规则: event=system.risk action=delete-rate-limit-rule status=received count={}", request.ids() == null ? 0 : request.ids().size());
        return riskAdminService.deleteRateLimitRules(request.ids());
    }

    @PostMapping("/ip-rules/page")
    public Page<RiskAdminVo.IpRule> pageIpRules(@Valid @RequestBody RiskQuery query) {
        log.debug("分页查询 IP 风控规则: event=system.risk action=list-ip-rule status=received pageNum={} pageSize={}", query.pageNum(), query.pageSize());
        return riskAdminConvert.toIpRulePage(riskAdminService.pageIpRules(query));
    }
    @PutMapping("/ip-rules")
    public Boolean saveIpRule(@RequestBody RiskAdminRequest.SaveIpRule request) {
        log.info("保存 IP 风控规则: event=system.risk action=save-ip-rule status=received id={} ruleStatus={}", request.id(), request.status());
        return riskAdminService.saveIpRule(riskAdminConvert.toPo(request));
    }
    @DeleteMapping("/ip-rules/{id}")
    @Operation(summary = "删除 IP 风控规则")
    public Boolean deleteIpRule(@PathVariable @NotNull Long id) {
        log.info("删除 IP 风控规则: event=system.risk action=delete-ip-rule status=received id={}", id);
        return riskAdminService.deleteIpRule(id);
    }
    @PostMapping("/ip-rules/batch-delete")
    @Operation(summary = "批量删除 IP 风控规则")
    public Boolean batchDeleteIpRules(@Valid @RequestBody RiskAdminRequest.BatchDelete request) {
        log.info("批量删除 IP 风控规则: event=system.risk action=delete-ip-rule status=received count={}", request.ids() == null ? 0 : request.ids().size());
        return riskAdminService.deleteIpRules(request.ids());
    }

    @PostMapping("/user-bans/page")
    public Page<RiskAdminVo.UserBan> pageUserBans(@Valid @RequestBody RiskQuery query) {
        log.debug("分页查询用户封禁: event=system.risk action=list-user-ban status=received pageNum={} pageSize={}", query.pageNum(), query.pageSize());
        return riskAdminConvert.toUserBanPage(riskAdminService.pageUserBans(query));
    }
    @PutMapping("/user-bans")
    public Boolean saveUserBan(@RequestBody RiskAdminRequest.SaveUserBan request) {
        log.info("保存用户封禁: event=system.risk action=save-user-ban status=received id={} userId={} banStatus={}", request.id(), request.userId(), request.status());
        return riskAdminService.saveUserBan(riskAdminConvert.toPo(request));
    }
    @DeleteMapping("/user-bans/{id}")
    @Operation(summary = "删除用户封禁记录")
    public Boolean deleteUserBan(@PathVariable @NotNull Long id) {
        log.info("删除用户封禁记录: event=system.risk action=delete-user-ban status=received id={}", id);
        return riskAdminService.deleteUserBan(id);
    }
    @PostMapping("/user-bans/batch-delete")
    @Operation(summary = "批量删除用户封禁记录")
    public Boolean batchDeleteUserBans(@Valid @RequestBody RiskAdminRequest.BatchDelete request) {
        log.info("批量删除用户封禁记录: event=system.risk action=delete-user-ban status=received count={}", request.ids() == null ? 0 : request.ids().size());
        return riskAdminService.deleteUserBans(request.ids());
    }
}
