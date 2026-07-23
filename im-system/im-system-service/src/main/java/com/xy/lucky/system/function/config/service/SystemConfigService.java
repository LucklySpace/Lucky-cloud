package com.xy.lucky.system.function.config.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xy.lucky.system.framework.auth.AdminSecurityContext;
import com.xy.lucky.system.function.config.domain.SysConfigPo;
import com.xy.lucky.system.function.config.dto.SystemConfigQuery;
import com.xy.lucky.system.function.config.mapper.SysConfigMapper;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
public class SystemConfigService {
    private static final List<String> SUPPORTED_VALUE_TYPES = List.of("string", "number", "boolean", "json");
    private static final List<String> SUPPORTED_SCOPES = List.of(
            SystemConfigKeys.SCOPE_ADMIN,
            SystemConfigKeys.SCOPE_SERVER,
            SystemConfigKeys.SCOPE_CLIENT,
            SystemConfigKeys.SCOPE_SHARED
    );

    private final SysConfigMapper configMapper;
    private final ObjectMapper objectMapper;
    private final SystemConfigCacheService configCacheService;

    public Page<SysConfigPo> page(SystemConfigQuery query) {
        QueryWrapper<SysConfigPo> wrapper = new QueryWrapper<SysConfigPo>()
                .eq("deleted", 0)
                .eq(StringUtils.hasText(query.category()), "category", trim(query.category()))
                .eq(StringUtils.hasText(query.scope()), "scope", normalizeScope(query.scope()))
                .eq(query.clientVisible() != null, "client_visible", query.clientVisible())
                .eq(StringUtils.hasText(query.valueType()), "value_type", normalizeValueType(query.valueType()))
                .eq(query.status() != null, "status", query.status())
                .and(StringUtils.hasText(query.keyword()), q -> q
                        .like("config_key", trim(query.keyword()))
                        .or()
                        .like("config_name", trim(query.keyword()))
                        .or()
                        .like("description", trim(query.keyword())))
                .orderByAsc("category")
                .orderByAsc("config_key");
        return configMapper.selectPage(new Page<>(query.current(), query.size()), wrapper);
    }

    public SysConfigPo detail(Long id) {
        SysConfigPo po = configMapper.selectById(id);
        if (po == null || Integer.valueOf(1).equals(po.getDeleted())) {
            throw new IllegalArgumentException("系统参数不存在");
        }
        return po;
    }

    public SysConfigPo getByKey(String key) {
        SysConfigPo po = configMapper.selectOne(new LambdaQueryWrapper<SysConfigPo>()
                .eq(SysConfigPo::getDeleted, 0)
                .eq(SysConfigPo::getConfigKey, key));
        if (po == null) {
            throw new IllegalArgumentException("系统参数不存在");
        }
        return po;
    }

    public List<SysConfigPo> listByKeys(List<String> keys) {
        List<String> normalized = keys.stream().filter(StringUtils::hasText).map(String::trim).distinct().toList();
        if (normalized.isEmpty()) {
            return List.of();
        }
        return configMapper.selectList(new LambdaQueryWrapper<SysConfigPo>()
                .eq(SysConfigPo::getDeleted, 0)
                .in(SysConfigPo::getConfigKey, normalized)
                .orderByAsc(SysConfigPo::getCategory)
                .orderByAsc(SysConfigPo::getConfigKey));
    }

    public List<String> categories() {
        QueryWrapper<SysConfigPo> wrapper = new QueryWrapper<SysConfigPo>()
                .select("DISTINCT category")
                .eq("deleted", 0)
                .orderByAsc("category");
        return configMapper.selectObjs(wrapper).stream()
                .filter(Objects::nonNull)
                .map(String::valueOf)
                .filter(StringUtils::hasText)
                .toList();
    }

    @Transactional(transactionManager = "systemTransactionManager")
    public SysConfigPo save(SysConfigPo po) {
        validateUniqueKey(po.getId(), po.getConfigKey());
        po.setValueType(normalizeValueType(po.getValueType()));
        po.setScope(normalizeScope(po.getScope()));
        po.setCategory(trim(po.getCategory()));
        po.setConfigKey(trim(po.getConfigKey()));
        po.setConfigName(trim(po.getConfigName()));
        validateValue(po.getValueType(), po.getConfigValue(), "参数值");
        validateValue(po.getValueType(), po.getDefaultValue(), "默认值");
        validateJson(po.getOptions(), "选项");

        OffsetDateTime now = OffsetDateTime.now();
        Long adminUserId = AdminSecurityContext.userId();
        po.setUpdatedAt(now);
        po.setUpdatedBy(adminUserId);
        po.setStatus(po.getStatus() == null ? 1 : po.getStatus());
        po.setBuiltIn(po.getBuiltIn() == null ? 0 : po.getBuiltIn());
        po.setClientVisible(po.getClientVisible() == null ? 0 : po.getClientVisible());
        po.setDeleted(0);
        if (po.getId() == null) {
            po.setCreatedAt(now);
            po.setCreatedBy(adminUserId);
            configMapper.insert(po);
        } else {
            configMapper.updateById(po);
        }
        configCacheService.publishAfterCommit();
        return po;
    }

    @Transactional(transactionManager = "systemTransactionManager")
    public SysConfigPo updateStatus(Long id, Integer status) {
        SysConfigPo po = detail(id);
        po.setStatus(status);
        po.setUpdatedBy(AdminSecurityContext.userId());
        po.setUpdatedAt(OffsetDateTime.now());
        configMapper.updateById(po);
        configCacheService.publishAfterCommit();
        return po;
    }

    @Transactional(transactionManager = "systemTransactionManager")
    public SysConfigPo restoreDefault(Long id) {
        SysConfigPo po = detail(id);
        po.setConfigValue(po.getDefaultValue());
        po.setUpdatedBy(AdminSecurityContext.userId());
        po.setUpdatedAt(OffsetDateTime.now());
        configMapper.updateById(po);
        configCacheService.publishAfterCommit();
        return po;
    }

    @Transactional(transactionManager = "systemTransactionManager")
    public boolean delete(Long id) {
        SysConfigPo po = detail(id);
        if (Integer.valueOf(1).equals(po.getBuiltIn())) {
            throw new IllegalArgumentException("内置参数不能删除");
        }
        po.setDeleted(1);
        po.setUpdatedBy(AdminSecurityContext.userId());
        po.setUpdatedAt(OffsetDateTime.now());
        boolean updated = configMapper.updateById(po) > 0;
        configCacheService.publishAfterCommit();
        return updated;
    }

    private void validateUniqueKey(Long id, String key) {
        Long count = configMapper.selectCount(new LambdaQueryWrapper<SysConfigPo>()
                .eq(SysConfigPo::getDeleted, 0)
                .eq(SysConfigPo::getConfigKey, trim(key))
                .ne(id != null, SysConfigPo::getId, id));
        if (count > 0) {
            throw new IllegalArgumentException("参数键已存在");
        }
    }

    private void validateValue(String valueType, String value, String fieldName) {
        if (!StringUtils.hasText(value)) {
            return;
        }
        switch (valueType) {
            case "number" -> parseNumber(value, fieldName);
            case "boolean" -> parseBoolean(value, fieldName);
            case "json" -> validateJson(value, fieldName);
            case "string" -> {
            }
            default -> throw new IllegalArgumentException("不支持的参数类型：" + valueType);
        }
    }

    private void parseNumber(String value, String fieldName) {
        try {
            new BigDecimal(value.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(fieldName + "必须是数字");
        }
    }

    private void parseBoolean(String value, String fieldName) {
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        if (!"true".equals(normalized) && !"false".equals(normalized)) {
            throw new IllegalArgumentException(fieldName + "必须是 true 或 false");
        }
    }

    private void validateJson(String value, String fieldName) {
        if (!StringUtils.hasText(value)) {
            return;
        }
        try {
            objectMapper.readTree(value);
        } catch (Exception e) {
            throw new IllegalArgumentException(fieldName + "不是合法 JSON", e);
        }
    }

    private String normalizeValueType(String valueType) {
        String normalized = StringUtils.hasText(valueType) ? valueType.trim().toLowerCase(Locale.ROOT) : "string";
        if (!SUPPORTED_VALUE_TYPES.contains(normalized)) {
            throw new IllegalArgumentException("不支持的参数类型：" + valueType);
        }
        return normalized;
    }

    private String normalizeScope(String scope) {
        String normalized = StringUtils.hasText(scope) ? scope.trim().toLowerCase(Locale.ROOT) : SystemConfigKeys.SCOPE_SERVER;
        if (!SUPPORTED_SCOPES.contains(normalized)) {
            throw new IllegalArgumentException("不支持的参数作用域：" + scope);
        }
        return normalized;
    }

    private String trim(String value) {
        return value == null ? null : value.trim();
    }
}
