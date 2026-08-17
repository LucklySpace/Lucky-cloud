package com.xy.lucky.system.function.risk.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.framework.common.service.AdminPageSupport;
import com.xy.lucky.system.function.risk.domain.ImRiskEventPo;
import com.xy.lucky.system.function.risk.dto.RiskQuery;
import com.xy.lucky.system.function.risk.mapper.ImRiskEventMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class RiskEventAdminService {

    private final ImRiskEventMapper riskEventMapper;

    public Page<ImRiskEventPo> page(RiskQuery query) {
        QueryWrapper<ImRiskEventPo> wrapper = new QueryWrapper<ImRiskEventPo>()
                .eq(query.userId() != null, "user_id", query.userId())
                .eq(hasText(query.scene()), "scene", query.scene())
                .eq(hasText(query.action()), "action", query.action())
                .eq(hasText(query.reasonCode()), "reason_code", query.reasonCode())
                .orderByDesc("create_time");
        AdminPageSupport.likeKeyword(wrapper, query.keyword(), "event_id", "device_id", "ip", "target_id");
        return AdminPageSupport.page(riskEventMapper, wrapper, query);
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
