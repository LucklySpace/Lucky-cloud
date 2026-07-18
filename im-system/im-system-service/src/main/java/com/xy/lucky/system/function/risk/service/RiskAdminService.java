package com.xy.lucky.system.function.risk.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.framework.common.service.AdminPageSupport;
import com.xy.lucky.system.function.risk.domain.ImRiskIpRulePo;
import com.xy.lucky.system.function.risk.domain.ImRiskLoginRulePo;
import com.xy.lucky.system.function.risk.domain.ImRiskRateLimitRulePo;
import com.xy.lucky.system.function.risk.domain.ImRiskUserBanPo;
import com.xy.lucky.system.function.risk.dto.RiskQuery;
import com.xy.lucky.system.function.risk.mapper.ImRiskIpRuleMapper;
import com.xy.lucky.system.function.risk.mapper.ImRiskLoginRuleMapper;
import com.xy.lucky.system.function.risk.mapper.ImRiskRateLimitRuleMapper;
import com.xy.lucky.system.function.risk.mapper.ImRiskUserBanMapper;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class RiskAdminService {
    private final ImRiskLoginRuleMapper loginRuleMapper;
    private final ImRiskRateLimitRuleMapper rateLimitRuleMapper;
    private final ImRiskIpRuleMapper ipRuleMapper;
    private final ImRiskUserBanMapper userBanMapper;

    public Page<ImRiskLoginRulePo> pageLoginRules(RiskQuery query) {
        QueryWrapper<ImRiskLoginRulePo> wrapper = applyBase(new QueryWrapper<ImRiskLoginRulePo>(), query).orderByDesc("update_time");
        AdminPageSupport.likeKeyword(wrapper, query.keyword(), "rule_name", "description");
        return AdminPageSupport.page(loginRuleMapper, wrapper, query);
    }

    public Page<ImRiskRateLimitRulePo> pageRateLimitRules(RiskQuery query) {
        QueryWrapper<ImRiskRateLimitRulePo> wrapper = applyBase(new QueryWrapper<ImRiskRateLimitRulePo>(), query).orderByDesc("update_time");
        AdminPageSupport.likeKeyword(wrapper, query.keyword(), "rule_name", "biz_scene", "description");
        return AdminPageSupport.page(rateLimitRuleMapper, wrapper, query);
    }

    public Page<ImRiskIpRulePo> pageIpRules(RiskQuery query) {
        QueryWrapper<ImRiskIpRulePo> wrapper = applyBase(new QueryWrapper<ImRiskIpRulePo>(), query).orderByDesc("update_time");
        AdminPageSupport.likeKeyword(wrapper, query.keyword(), "ip_value", "reason");
        return AdminPageSupport.page(ipRuleMapper, wrapper, query);
    }

    public Page<ImRiskUserBanPo> pageUserBans(RiskQuery query) {
        QueryWrapper<ImRiskUserBanPo> wrapper = applyBase(new QueryWrapper<ImRiskUserBanPo>(), query)
                .eq(query.userId() != null, "user_id", query.userId())
                .orderByDesc("update_time");
        AdminPageSupport.likeKeyword(wrapper, query.keyword(), "reason");
        return AdminPageSupport.page(userBanMapper, wrapper, query);
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean saveLoginRule(ImRiskLoginRulePo po) { return save(loginRuleMapper, po); }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean saveRateLimitRule(ImRiskRateLimitRulePo po) { return save(rateLimitRuleMapper, po); }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean saveIpRule(ImRiskIpRulePo po) { return save(ipRuleMapper, po); }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean saveUserBan(ImRiskUserBanPo po) { return save(userBanMapper, po); }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteLoginRule(Long id) { return softDelete(loginRuleMapper, id); }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteRateLimitRule(Long id) { return softDelete(rateLimitRuleMapper, id); }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteIpRule(Long id) { return softDelete(ipRuleMapper, id); }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteUserBan(Long id) { return softDelete(userBanMapper, id); }

    private <T> QueryWrapper<T> applyBase(QueryWrapper<T> wrapper, RiskQuery query) {
        return wrapper
                .eq("deleted", false)
                .eq(query.status() != null, "status", query.status())
                .eq(query.actionType() != null, "action_type", query.actionType());
    }

    private boolean save(BaseMapper mapper, Object po) {
        try {
            po.getClass().getMethod("setUpdateTime", LocalDateTime.class).invoke(po, LocalDateTime.now());
            Object id = po.getClass().getMethod("getId").invoke(po);
            if (id == null) {
                po.getClass().getMethod("setCreateTime", LocalDateTime.class).invoke(po, LocalDateTime.now());
                po.getClass().getMethod("setDeleted", Boolean.class).invoke(po, false);
                return mapper.insert(po) > 0;
            }
            return mapper.updateById(po) > 0;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("保存风控配置失败", e);
        }
    }

    private boolean softDelete(BaseMapper mapper, Long id) {
        Object po = mapper.selectById(id);
        if (po == null) return false;
        try {
            po.getClass().getMethod("setDeleted", Boolean.class).invoke(po, true);
            po.getClass().getMethod("setUpdateTime", LocalDateTime.class).invoke(po, LocalDateTime.now());
            return mapper.updateById(po) > 0;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("删除风控配置失败", e);
        }
    }
}
