package com.xy.lucky.system.function.risk.convert;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.function.risk.domain.ImRiskIpRulePo;
import com.xy.lucky.system.function.risk.domain.ImRiskLoginRulePo;
import com.xy.lucky.system.function.risk.domain.ImRiskRateLimitRulePo;
import com.xy.lucky.system.function.risk.domain.ImRiskUserBanPo;
import com.xy.lucky.system.function.risk.dto.RiskAdminRequest;
import com.xy.lucky.system.function.risk.dto.RiskAdminVo;
import org.mapstruct.Mapper;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;

import java.util.List;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface RiskAdminConvert {
    RiskAdminVo.LoginRule toVo(ImRiskLoginRulePo source);
    RiskAdminVo.RateLimitRule toVo(ImRiskRateLimitRulePo source);
    RiskAdminVo.IpRule toVo(ImRiskIpRulePo source);
    RiskAdminVo.UserBan toVo(ImRiskUserBanPo source);
    ImRiskLoginRulePo toPo(RiskAdminRequest.SaveLoginRule source);
    ImRiskRateLimitRulePo toPo(RiskAdminRequest.SaveRateLimitRule source);
    ImRiskIpRulePo toPo(RiskAdminRequest.SaveIpRule source);
    ImRiskUserBanPo toPo(RiskAdminRequest.SaveUserBan source);

    default Page<RiskAdminVo.LoginRule> toLoginRulePage(Page<ImRiskLoginRulePo> source) { return mapPage(source, this::toVo); }
    default Page<RiskAdminVo.RateLimitRule> toRateLimitRulePage(Page<ImRiskRateLimitRulePo> source) { return mapPage(source, this::toVo); }
    default Page<RiskAdminVo.IpRule> toIpRulePage(Page<ImRiskIpRulePo> source) { return mapPage(source, this::toVo); }
    default Page<RiskAdminVo.UserBan> toUserBanPage(Page<ImRiskUserBanPo> source) { return mapPage(source, this::toVo); }

    private static <S, T> Page<T> mapPage(Page<S> source, java.util.function.Function<S, T> converter) {
        Page<T> target = new Page<>(source.getCurrent(), source.getSize(), source.getTotal());
        target.setPages(source.getPages());
        List<T> records = source.getRecords() == null ? List.of() : source.getRecords().stream().map(converter).toList();
        target.setRecords(records);
        return target;
    }
}
