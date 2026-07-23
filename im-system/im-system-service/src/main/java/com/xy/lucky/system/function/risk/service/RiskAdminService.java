package com.xy.lucky.system.function.risk.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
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
import java.util.List;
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
    public boolean saveLoginRule(ImRiskLoginRulePo po) {
        prepareLoginRule(po);
        if (po.getId() == null) {
            return loginRuleMapper.insert(po) > 0;
        }
        return loginRuleMapper.updateById(po) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean saveRateLimitRule(ImRiskRateLimitRulePo po) {
        prepareRateLimitRule(po);
        if (po.getId() == null) {
            return rateLimitRuleMapper.insert(po) > 0;
        }
        return rateLimitRuleMapper.updateById(po) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean saveIpRule(ImRiskIpRulePo po) {
        prepareIpRule(po);
        if (po.getId() == null) {
            return ipRuleMapper.insert(po) > 0;
        }
        return ipRuleMapper.updateById(po) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean saveUserBan(ImRiskUserBanPo po) {
        prepareUserBan(po);
        if (po.getId() == null) {
            return userBanMapper.insert(po) > 0;
        }
        return userBanMapper.updateById(po) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteLoginRule(Long id) {
        ImRiskLoginRulePo po = loginRuleMapper.selectById(id);
        if (po == null) {
            return false;
        }
        po.setDeleted(true);
        po.setUpdateTime(LocalDateTime.now());
        return loginRuleMapper.updateById(po) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteLoginRules(List<Long> ids) {
        List<ImRiskLoginRulePo> records = loginRuleMapper.selectBatchIds(ids);
        LocalDateTime now = LocalDateTime.now();
        records.forEach(record -> {
            record.setDeleted(true);
            record.setUpdateTime(now);
            loginRuleMapper.updateById(record);
        });
        return !records.isEmpty();
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteRateLimitRule(Long id) {
        ImRiskRateLimitRulePo po = rateLimitRuleMapper.selectById(id);
        if (po == null) {
            return false;
        }
        po.setDeleted(true);
        po.setUpdateTime(LocalDateTime.now());
        return rateLimitRuleMapper.updateById(po) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteRateLimitRules(List<Long> ids) {
        List<ImRiskRateLimitRulePo> records = rateLimitRuleMapper.selectBatchIds(ids);
        LocalDateTime now = LocalDateTime.now();
        records.forEach(record -> {
            record.setDeleted(true);
            record.setUpdateTime(now);
            rateLimitRuleMapper.updateById(record);
        });
        return !records.isEmpty();
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteIpRule(Long id) {
        ImRiskIpRulePo po = ipRuleMapper.selectById(id);
        if (po == null) {
            return false;
        }
        po.setDeleted(true);
        po.setUpdateTime(LocalDateTime.now());
        return ipRuleMapper.updateById(po) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteIpRules(List<Long> ids) {
        List<ImRiskIpRulePo> records = ipRuleMapper.selectBatchIds(ids);
        LocalDateTime now = LocalDateTime.now();
        records.forEach(record -> {
            record.setDeleted(true);
            record.setUpdateTime(now);
            ipRuleMapper.updateById(record);
        });
        return !records.isEmpty();
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteUserBan(Long id) {
        ImRiskUserBanPo po = userBanMapper.selectById(id);
        if (po == null) {
            return false;
        }
        po.setDeleted(true);
        po.setUpdateTime(LocalDateTime.now());
        return userBanMapper.updateById(po) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteUserBans(List<Long> ids) {
        List<ImRiskUserBanPo> records = userBanMapper.selectBatchIds(ids);
        LocalDateTime now = LocalDateTime.now();
        records.forEach(record -> {
            record.setDeleted(true);
            record.setUpdateTime(now);
            userBanMapper.updateById(record);
        });
        return !records.isEmpty();
    }

    private <T> QueryWrapper<T> applyBase(QueryWrapper<T> wrapper, RiskQuery query) {
        return wrapper
                .eq("deleted", false)
                .eq(query.status() != null, "status", query.status())
                .eq(query.actionType() != null, "action_type", query.actionType());
    }

    private void prepareLoginRule(ImRiskLoginRulePo po) {
        if (po == null) {
            throw new IllegalArgumentException("登录风控规则不能为空");
        }
        if (po.getThreshold() != null && po.getThreshold() <= 0) {
            throw new IllegalArgumentException("登录风控阈值必须大于 0");
        }
        prepareAuditFields(po);
    }

    private void prepareRateLimitRule(ImRiskRateLimitRulePo po) {
        if (po == null) {
            throw new IllegalArgumentException("反刷限流规则不能为空");
        }
        if (po.getThreshold() != null && po.getThreshold() <= 0) {
            throw new IllegalArgumentException("反刷阈值必须大于 0");
        }
        prepareAuditFields(po);
    }

    private void prepareIpRule(ImRiskIpRulePo po) {
        if (po == null) {
            throw new IllegalArgumentException("IP 风控规则不能为空");
        }
        prepareAuditFields(po);
    }

    private void prepareUserBan(ImRiskUserBanPo po) {
        if (po == null) {
            throw new IllegalArgumentException("封禁记录不能为空");
        }
        if (po.getUserId() == null) {
            throw new IllegalArgumentException("封禁用户不能为空");
        }
        prepareAuditFields(po);
    }

    private void prepareAuditFields(ImRiskLoginRulePo po) {
        LocalDateTime now = LocalDateTime.now();
        po.setUpdateTime(now);
        if (po.getStatus() == null) {
            po.setStatus((short) 1);
        }
        if (po.getId() == null) {
            po.setCreateTime(now);
            po.setDeleted(false);
        }
    }

    private void prepareAuditFields(ImRiskRateLimitRulePo po) {
        LocalDateTime now = LocalDateTime.now();
        po.setUpdateTime(now);
        if (po.getStatus() == null) {
            po.setStatus((short) 1);
        }
        if (po.getId() == null) {
            po.setCreateTime(now);
            po.setDeleted(false);
        }
    }

    private void prepareAuditFields(ImRiskIpRulePo po) {
        LocalDateTime now = LocalDateTime.now();
        po.setUpdateTime(now);
        if (po.getStatus() == null) {
            po.setStatus((short) 1);
        }
        if (po.getId() == null) {
            po.setCreateTime(now);
            po.setDeleted(false);
        }
    }

    private void prepareAuditFields(ImRiskUserBanPo po) {
        LocalDateTime now = LocalDateTime.now();
        po.setUpdateTime(now);
        if (po.getStatus() == null) {
            po.setStatus((short) 1);
        }
        if (po.getId() == null) {
            po.setCreateTime(now);
            po.setDeleted(false);
        }
    }
}
