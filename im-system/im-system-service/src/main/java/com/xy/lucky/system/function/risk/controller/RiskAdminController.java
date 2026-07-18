package com.xy.lucky.system.function.risk.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.framework.auth.RequirePermission;
import com.xy.lucky.system.function.risk.convert.RiskAdminConvert;
import com.xy.lucky.system.function.risk.dto.RiskAdminRequest;
import com.xy.lucky.system.function.risk.dto.RiskAdminVo;
import com.xy.lucky.system.function.risk.dto.RiskQuery;
import com.xy.lucky.system.function.risk.service.RiskAdminService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/{version}/im-admin/risk")
@RequirePermission("im:risk")
public class RiskAdminController {
    private final RiskAdminService riskAdminService;
    private final RiskAdminConvert riskAdminConvert;

    @PostMapping("/login-rules/page")
    public Page<RiskAdminVo.LoginRule> pageLoginRules(@Valid @RequestBody RiskQuery query) { return riskAdminConvert.toLoginRulePage(riskAdminService.pageLoginRules(query)); }
    @PutMapping("/login-rules")
    public Boolean saveLoginRule(@RequestBody RiskAdminRequest.SaveLoginRule request) { return riskAdminService.saveLoginRule(riskAdminConvert.toPo(request)); }
    @DeleteMapping("/login-rules/{id}")
    public Boolean deleteLoginRule(@PathVariable @NotNull Long id) { return riskAdminService.deleteLoginRule(id); }

    @PostMapping("/rate-limit-rules/page")
    public Page<RiskAdminVo.RateLimitRule> pageRateLimitRules(@Valid @RequestBody RiskQuery query) { return riskAdminConvert.toRateLimitRulePage(riskAdminService.pageRateLimitRules(query)); }
    @PutMapping("/rate-limit-rules")
    public Boolean saveRateLimitRule(@RequestBody RiskAdminRequest.SaveRateLimitRule request) { return riskAdminService.saveRateLimitRule(riskAdminConvert.toPo(request)); }
    @DeleteMapping("/rate-limit-rules/{id}")
    public Boolean deleteRateLimitRule(@PathVariable @NotNull Long id) { return riskAdminService.deleteRateLimitRule(id); }

    @PostMapping("/ip-rules/page")
    public Page<RiskAdminVo.IpRule> pageIpRules(@Valid @RequestBody RiskQuery query) { return riskAdminConvert.toIpRulePage(riskAdminService.pageIpRules(query)); }
    @PutMapping("/ip-rules")
    public Boolean saveIpRule(@RequestBody RiskAdminRequest.SaveIpRule request) { return riskAdminService.saveIpRule(riskAdminConvert.toPo(request)); }
    @DeleteMapping("/ip-rules/{id}")
    public Boolean deleteIpRule(@PathVariable @NotNull Long id) { return riskAdminService.deleteIpRule(id); }

    @PostMapping("/user-bans/page")
    public Page<RiskAdminVo.UserBan> pageUserBans(@Valid @RequestBody RiskQuery query) { return riskAdminConvert.toUserBanPage(riskAdminService.pageUserBans(query)); }
    @PutMapping("/user-bans")
    public Boolean saveUserBan(@RequestBody RiskAdminRequest.SaveUserBan request) { return riskAdminService.saveUserBan(riskAdminConvert.toPo(request)); }
    @DeleteMapping("/user-bans/{id}")
    public Boolean deleteUserBan(@PathVariable @NotNull Long id) { return riskAdminService.deleteUserBan(id); }
}
