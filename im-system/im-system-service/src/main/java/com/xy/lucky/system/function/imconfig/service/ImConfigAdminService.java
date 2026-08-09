package com.xy.lucky.system.function.imconfig.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xy.lucky.general.exception.BusinessException;
import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.system.function.imconfig.domain.ConfigScope;
import com.xy.lucky.system.function.imconfig.domain.ImConfigPo;
import com.xy.lucky.system.function.imconfig.dto.ImConfigRequest;
import com.xy.lucky.system.function.imconfig.dto.ImConfigVo;
import com.xy.lucky.system.function.imconfig.mapper.ImConfigMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;

/**
 * IM 运行时配置管理（业务库 im_config）。
 *
 * <p>凭证类配置（如短信渠道）经后台编辑入库；保存成功即发布 Redis 快照，消费方约 30s 内生效。
 * json 类型入库前做合法性校验——坏 JSON 宁可在管理端被拒，也不能发布出去让消费方 fail-open 静默回退。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ImConfigAdminService {

    private final ImConfigMapper imConfigMapper;
    private final ImConfigCacheService imConfigCacheService;
    private final ObjectMapper objectMapper;

    public List<ImConfigVo> list() {
        return imConfigMapper.selectList(new LambdaQueryWrapper<ImConfigPo>()
                        .eq(ImConfigPo::getDeleted, false)
                        .orderByAsc(ImConfigPo::getConfigKey))
                .stream()
                .map(this::toVo)
                .toList();
    }

    public ImConfigVo update(ImConfigRequest request) {
        ImConfigPo row = imConfigMapper.selectOne(new LambdaQueryWrapper<ImConfigPo>()
                .eq(ImConfigPo::getConfigKey, request.configKey())
                .eq(ImConfigPo::getDeleted, false));
        if (row == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "配置不存在: " + request.configKey());
        }
        if (request.configValue() != null) {
            validateValue(row.getValueType(), request.configValue());
            row.setConfigValue(request.configValue());
        }
        if (StringUtils.hasText(request.configName())) {
            row.setConfigName(request.configName());
        }
        if (StringUtils.hasText(request.scope())) {
            row.setScope(validateScope(request.scope()));
        }
        if (request.enabled() != null) {
            row.setEnabled(request.enabled());
        }
        if (request.description() != null) {
            row.setDescription(request.description());
        }
        imConfigMapper.updateById(row);
        imConfigCacheService.publishAfterCommit();
        log.info("IM 运行时配置已更新并发布: key={}, enabled={}", row.getConfigKey(), row.getEnabled());
        return toVo(row);
    }

    /** json 类型强校验:坏 JSON 在管理端即被拒,不允许进快照。 */
    private void validateValue(String valueType, String value) {
        if (!"json".equalsIgnoreCase(valueType)) {
            return;
        }
        try {
            objectMapper.readTree(value);
        } catch (Exception e) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "配置值不是合法 JSON: " + e.getMessage());
        }
    }

    /** 可见范围强校验:非法值在管理端即被拒(而非静默回退 SERVER),避免误标后排查困难。 */
    private String validateScope(String scope) {
        String normalized = scope.trim().toUpperCase();
        try {
            return ConfigScope.valueOf(normalized).name();
        } catch (IllegalArgumentException e) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "可见范围只能是 SERVER/CLIENT/BOTH: " + scope);
        }
    }

    private ImConfigVo toVo(ImConfigPo po) {
        return new ImConfigVo(po.getId(), po.getConfigKey(), po.getConfigName(), po.getConfigValue(),
                po.getValueType(), po.getScope(), po.getEnabled(), po.getDescription(), po.getUpdateTime());
    }
}
