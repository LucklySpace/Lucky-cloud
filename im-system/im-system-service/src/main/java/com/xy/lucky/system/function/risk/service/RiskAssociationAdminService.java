package com.xy.lucky.system.function.risk.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.framework.common.service.AdminPageSupport;
import com.xy.lucky.system.function.risk.domain.ImRiskAssociationPo;
import com.xy.lucky.system.function.risk.dto.RiskQuery;
import com.xy.lucky.system.function.risk.mapper.ImRiskAssociationMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class RiskAssociationAdminService {

    private final ImRiskAssociationMapper associationMapper;

    public Page<ImRiskAssociationPo> page(RiskQuery query) {
        QueryWrapper<ImRiskAssociationPo> wrapper = new QueryWrapper<ImRiskAssociationPo>()
                .orderByDesc("last_seen");
        AdminPageSupport.likeKeyword(wrapper, query.keyword(), "source_key", "target_key");
        return AdminPageSupport.page(associationMapper, wrapper, query);
    }
}
