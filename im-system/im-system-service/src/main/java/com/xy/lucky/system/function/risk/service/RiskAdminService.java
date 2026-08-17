package com.xy.lucky.system.function.risk.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.framework.auth.AdminSecurityContext;
import com.xy.lucky.system.framework.common.service.AdminPageSupport;
import com.xy.lucky.system.function.risk.domain.*;
import com.xy.lucky.system.function.risk.dto.RiskQuery;
import com.xy.lucky.system.function.risk.mapper.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class RiskAdminService {
    private static final Set<String> PROFILE_TYPES = Set.of("USER", "DEVICE", "IP", "GROUP");
    private static final Set<String> RATE_DIMENSIONS = Set.of(
            "USER", "ACCOUNT", "DEVICE", "IP", "TARGET", "USER_TARGET", "USER_CONTENT");
    private static final Set<String> SCENES = Set.of(
            "LOGIN", "SMS_SEND", "MESSAGE_SEND", "FRIEND_REQUEST", "GROUP_CREATE", "GROUP_INVITE",
            "FILE_UPLOAD", "CALL_START", "REPORT_SUBMIT");
    private static final Set<String> ACTIONS = Set.of(
            "ALLOW", "RECORD", "CHALLENGE", "REVIEW", "THROTTLE", "REJECT", "BAN");
    private static final Set<String> PUNISHMENT_TYPES = Set.of(
            "WARN", "MUTE", "LIMIT_MESSAGE", "LIMIT_STRANGER", "LIMIT_FRIEND", "LIMIT_GROUP",
            "LIMIT_UPLOAD", "FORCE_VERIFY", "KICK", "TEMP_BAN", "PERM_BAN");
    private static final Set<String> OPERATORS = Set.of("EXISTS", "EQ", "NE", "GT", "GTE", "LT", "LTE", "CONTAINS");
    private static final Set<String> NUMERIC_OPERATORS = Set.of("GT", "GTE", "LT", "LTE");
    private static final Set<String> BOOLEAN_OPERATORS = Set.of("EXISTS", "EQ", "NE");
    private static final Set<String> BOOLEAN_VALUES = Set.of("true", "false");
    private static final Set<String> NUMERIC_FEATURES = Set.of(
            "recipientCount", "contentLength", "contentRiskScore", "memberCount",
            "accountAgeDays", "loginFailureCount", "deviceAccountCount", "reportCount", "replyRate");
    private static final Set<String> BOOLEAN_FEATURES = Set.of(
            "newDevice", "newCountry", "highRiskAsn", "hasUrl", "isStranger");
    private static final java.util.Map<String, Set<String>> SCENE_FEATURES = java.util.Map.of(
            "LOGIN", Set.of("authType", "accountAgeDays", "loginFailureCount", "newDevice", "newCountry",
                    "deviceAccountCount", "highRiskAsn"),
            "SMS_SEND", Set.of("accountAgeDays", "deviceAccountCount", "highRiskAsn"),
            "MESSAGE_SEND", Set.of("contentType", "conversationType", "recipientCount", "contentLength",
                    "contentHash", "hasUrl", "contentRiskScore", "isStranger", "accountAgeDays", "replyRate"),
            "FRIEND_REQUEST", Set.of("accountAgeDays", "deviceAccountCount", "replyRate", "reportCount"),
            "GROUP_CREATE", Set.of("memberCount", "accountAgeDays", "reportCount"),
            "GROUP_INVITE", Set.of("memberCount", "accountAgeDays", "reportCount"),
            "FILE_UPLOAD", Set.of("contentType", "contentRiskScore", "accountAgeDays"),
            "CALL_START", Set.of("isStranger", "accountAgeDays", "reportCount"),
            "REPORT_SUBMIT", Set.of("accountAgeDays", "reportCount"));

    private final ImRiskLoginRuleMapper loginRuleMapper;
    private final ImRiskRateLimitRuleMapper rateLimitRuleMapper;
    private final ImRiskIpRuleMapper ipRuleMapper;
    private final ImRiskUserBanMapper userBanMapper;
    private final ImRiskProfileMapper profileMapper;
    private final ImRiskPunishmentMapper punishmentMapper;
    private final ImRiskRuleMapper ruleMapper;
    private final ObjectMapper objectMapper;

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

    public Page<ImRiskProfilePo> pageProfiles(RiskQuery query) {
        QueryWrapper<ImRiskProfilePo> wrapper = new QueryWrapper<ImRiskProfilePo>()
                .eq(query.status() != null, "status", query.status())
                .orderByDesc("risk_score").orderByDesc("update_time");
        AdminPageSupport.likeKeyword(wrapper, query.keyword(), "subject_key");
        return AdminPageSupport.page(profileMapper, wrapper, query);
    }

    public Page<ImRiskPunishmentPo> pagePunishments(RiskQuery query) {
        QueryWrapper<ImRiskPunishmentPo> wrapper = new QueryWrapper<ImRiskPunishmentPo>()
                .eq(query.status() != null, "status", query.status())
                .eq(query.userId() != null, "user_id", query.userId())
                .orderByDesc("update_time");
        AdminPageSupport.likeKeyword(wrapper, query.keyword(), "reason", "punishment_type");
        return AdminPageSupport.page(punishmentMapper, wrapper, query);
    }

    public Page<ImRiskRulePo> pageFeatureRules(RiskQuery query) {
        QueryWrapper<ImRiskRulePo> wrapper = new QueryWrapper<ImRiskRulePo>()
                .eq("deleted", false)
                .eq(query.status() != null, "status", query.status())
                .orderByDesc("priority").orderByDesc("update_time");
        AdminPageSupport.likeKeyword(wrapper, query.keyword(), "rule_code", "rule_name", "description");
        return AdminPageSupport.page(ruleMapper, wrapper, query);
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
        po.setOperatorId(AdminSecurityContext.userId());
        if (po.getId() == null) {
            return userBanMapper.insert(po) > 0;
        }
        return userBanMapper.updateById(po) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean saveProfile(ImRiskProfilePo po) {
        if (po != null && po.getSubjectType() != null) {
            po.setSubjectType(po.getSubjectType().trim().toUpperCase(java.util.Locale.ROOT));
        }
        if (po == null || !PROFILE_TYPES.contains(po.getSubjectType()) || po.getSubjectKey() == null
                || po.getSubjectKey().isBlank()) {
            throw new IllegalArgumentException("风险画像主体非法");
        }
        if (po.getRiskScore() == null || po.getRiskScore() < 0 || po.getRiskScore() > 100) {
            throw new IllegalArgumentException("画像风险分必须在 0 到 100 之间");
        }
        validateJsonObject(po.getFeatureData(), "画像特征");
        prepareAuditFields(po);
        return po.getId() == null ? profileMapper.insert(po) > 0 : profileMapper.updateById(po) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean savePunishment(ImRiskPunishmentPo po) {
        if (po == null || po.getUserId() == null || po.getPunishmentType() == null || po.getAction() == null) {
            throw new IllegalArgumentException("处罚对象、类型和动作不能为空");
        }
        po.setPunishmentType(po.getPunishmentType().trim().toUpperCase(java.util.Locale.ROOT));
        po.setAction(po.getAction().trim().toUpperCase(java.util.Locale.ROOT));
        if (!PUNISHMENT_TYPES.contains(po.getPunishmentType()) || !ACTIONS.contains(po.getAction())
                || "ALLOW".equals(po.getAction())) {
            throw new IllegalArgumentException("处罚类型或动作非法");
        }
        if (po.getStartTime() == null) {
            po.setStartTime(LocalDateTime.now());
        }
        if (po.getExpireTime() != null && !po.getExpireTime().isAfter(po.getStartTime())) {
            throw new IllegalArgumentException("处罚结束时间必须晚于开始时间");
        }
        validateJsonObject(po.getEvidence(), "处罚证据");
        prepareAuditFields(po);
        po.setOperatorId(AdminSecurityContext.userId());
        return po.getId() == null ? punishmentMapper.insert(po) > 0 : punishmentMapper.updateById(po) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean saveFeatureRule(ImRiskRulePo po) {
        if (po == null || po.getRuleCode() == null || po.getRuleCode().isBlank()
                || po.getBizScene() == null || po.getAction() == null) {
            throw new IllegalArgumentException("规则编码、场景和动作不能为空");
        }
        if (po.getScore() == null || po.getScore() < 0 || po.getScore() > 100) {
            throw new IllegalArgumentException("特征规则风险分必须在 0 到 100 之间");
        }
        po.setRuleCode(po.getRuleCode().trim().toUpperCase(java.util.Locale.ROOT));
        po.setBizScene(po.getBizScene().trim().toUpperCase(java.util.Locale.ROOT));
        po.setAction(po.getAction().trim().toUpperCase(java.util.Locale.ROOT));
        if (!SCENES.contains(po.getBizScene()) || !ACTIONS.contains(po.getAction())) {
            throw new IllegalArgumentException("特征规则场景或动作非法");
        }
        validateConditions(po.getConditions(), po.getBizScene());
        prepareAuditFields(po);
        if (po.getId() != null) {
            ImRiskRulePo existing = ruleMapper.selectById(po.getId());
            if (existing == null) {
                throw new IllegalArgumentException("特征规则不存在");
            }
            po.setRuleVersion(existing.getRuleVersion() + 1);
        }
        return po.getId() == null ? ruleMapper.insert(po) > 0 : ruleMapper.updateById(po) > 0;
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
        if (po.getRuleName() == null || po.getRuleName().isBlank() || po.getThreshold() == null
                || po.getThreshold() <= 0 || po.getWindowSeconds() == null || po.getWindowSeconds() <= 0) {
            throw new IllegalArgumentException("登录风控阈值必须大于 0");
        }
        po.setDimension(po.getDimension() == null ? null
                : po.getDimension().trim().toUpperCase(java.util.Locale.ROOT));
        if (!RATE_DIMENSIONS.contains(po.getDimension())) {
            throw new IllegalArgumentException("不支持的登录限流维度");
        }
        if (po.getScore() == null || po.getScore() < 0 || po.getScore() > 100) {
            throw new IllegalArgumentException("登录规则风险分必须在 0 到 100 之间");
        }
        prepareAuditFields(po);
    }

    private void prepareRateLimitRule(ImRiskRateLimitRulePo po) {
        if (po == null) {
            throw new IllegalArgumentException("反刷限流规则不能为空");
        }
        if (po.getRuleName() == null || po.getRuleName().isBlank() || po.getThreshold() == null
                || po.getThreshold() <= 0 || po.getWindowSeconds() == null || po.getWindowSeconds() <= 0) {
            throw new IllegalArgumentException("反刷阈值必须大于 0");
        }
        normalizeScene(po);
        po.setDimension(po.getDimension() == null ? null
                : po.getDimension().trim().toUpperCase(java.util.Locale.ROOT));
        if (!RATE_DIMENSIONS.contains(po.getDimension())) {
            throw new IllegalArgumentException("不支持的限流维度");
        }
        if (po.getScore() == null || po.getScore() < 0 || po.getScore() > 100) {
            throw new IllegalArgumentException("限流规则风险分必须在 0 到 100 之间");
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

    private void prepareAuditFields(ImRiskProfilePo po) {
        LocalDateTime now = LocalDateTime.now();
        po.setUpdateTime(now);
        if (po.getStatus() == null) {
            po.setStatus((short) 1);
        }
        if (po.getRiskTags() == null) {
            po.setRiskTags(List.of());
        }
        if (po.getFeatureData() == null || po.getFeatureData().isBlank()) {
            po.setFeatureData("{}");
        }
        if (po.getId() == null) {
            po.setCreateTime(now);
        }
    }

    private void prepareAuditFields(ImRiskPunishmentPo po) {
        LocalDateTime now = LocalDateTime.now();
        po.setUpdateTime(now);
        if (po.getStatus() == null) {
            po.setStatus((short) 1);
        }
        if (po.getEvidence() == null || po.getEvidence().isBlank()) {
            po.setEvidence("{}");
        }
        if (po.getAppealStatus() == null || po.getAppealStatus().isBlank()) {
            po.setAppealStatus("NONE");
        }
        if (po.getId() == null) {
            po.setCreateTime(now);
        }
    }

    private void prepareAuditFields(ImRiskRulePo po) {
        LocalDateTime now = LocalDateTime.now();
        po.setUpdateTime(now);
        if (po.getStatus() == null) {
            po.setStatus((short) 1);
        }
        if (po.getPriority() == null) {
            po.setPriority(0);
        }
        if (po.getRiskTags() == null) {
            po.setRiskTags(List.of());
        }
        if (po.getId() == null) {
            po.setCreateTime(now);
            po.setDeleted(false);
            po.setRuleVersion(1L);
        }
    }

    private void validateConditions(String conditions, String scene) {
        try {
            JsonNode root = objectMapper.readTree(conditions);
            if (!root.isArray() || root.isEmpty()) {
                throw new IllegalArgumentException("规则条件必须是非空 JSON 数组");
            }
            for (JsonNode condition : root) {
                String feature = condition.path("feature").asText().trim();
                String operator = condition.path("operator").asText().trim().toUpperCase(java.util.Locale.ROOT);
                String value = condition.path("value").isMissingNode() ? null : condition.path("value").asText();
                if (feature.isBlank() || operator.isBlank()) {
                    throw new IllegalArgumentException("每个规则条件必须包含 feature 和 operator");
                }
                if (!OPERATORS.contains(operator)) {
                    throw new IllegalArgumentException("规则条件包含不支持的操作符");
                }
                if (!SCENE_FEATURES.getOrDefault(scene, Set.of()).contains(feature)) {
                    throw new IllegalArgumentException("场景 " + scene + " 不支持特征 " + feature);
                }
                if (!"EXISTS".equals(operator) && (value == null || value.isBlank())) {
                    throw new IllegalArgumentException("非 EXISTS 条件必须填写比较值");
                }
                if (NUMERIC_OPERATORS.contains(operator)) {
                    if (!NUMERIC_FEATURES.contains(feature)) {
                        throw new IllegalArgumentException("特征 " + feature + " 不支持数值比较");
                    }
                    try {
                        double numericValue = Double.parseDouble(value);
                        if (!Double.isFinite(numericValue)) {
                            throw new NumberFormatException("非有限数值");
                        }
                    } catch (NumberFormatException exception) {
                        throw new IllegalArgumentException("数值比较条件的值非法", exception);
                    }
                }
                if ("CONTAINS".equals(operator)
                        && (NUMERIC_FEATURES.contains(feature) || BOOLEAN_FEATURES.contains(feature))) {
                    throw new IllegalArgumentException("特征 " + feature + " 不支持包含比较");
                }
                if (BOOLEAN_FEATURES.contains(feature) && !BOOLEAN_OPERATORS.contains(operator)) {
                    throw new IllegalArgumentException("布尔特征 " + feature + " 的操作符非法");
                }
                if (BOOLEAN_FEATURES.contains(feature) && !"EXISTS".equals(operator)
                        && !BOOLEAN_VALUES.contains(value.toLowerCase(java.util.Locale.ROOT))) {
                    throw new IllegalArgumentException("布尔特征比较值只能是 true 或 false");
                }
            }
        } catch (tools.jackson.core.JacksonException exception) {
            throw new IllegalArgumentException("规则条件不是合法 JSON", exception);
        }
    }

    private void validateJsonObject(String value, String name) {
        if (value == null || value.isBlank()) {
            return;
        }
        try {
            if (!objectMapper.readTree(value).isObject()) {
                throw new IllegalArgumentException(name + "必须是 JSON 对象");
            }
        } catch (tools.jackson.core.JacksonException exception) {
            throw new IllegalArgumentException(name + "不是合法 JSON", exception);
        }
    }

    private void normalizeScene(ImRiskRateLimitRulePo po) {
        po.setBizScene(po.getBizScene() == null ? null
                : po.getBizScene().trim().toUpperCase(java.util.Locale.ROOT));
        if (!SCENES.contains(po.getBizScene())) {
            throw new IllegalArgumentException("不支持的风控场景");
        }
    }
}
