package com.xy.lucky.system.function.risk.convert;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.function.risk.domain.*;
import com.xy.lucky.system.function.risk.dto.RiskAdminRequest;
import com.xy.lucky.system.function.risk.dto.RiskAdminVo;
import org.mapstruct.Mapper;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;

import java.util.List;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, uses = RiskConditionCodec.class,
        unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface RiskAdminConvert {
    RiskAdminVo.Event toVo(ImRiskEventPo source);
    RiskAdminVo.LoginRule toVo(ImRiskLoginRulePo source);
    RiskAdminVo.RateLimitRule toVo(ImRiskRateLimitRulePo source);
    RiskAdminVo.IpRule toVo(ImRiskIpRulePo source);
    RiskAdminVo.UserBan toVo(ImRiskUserBanPo source);

    RiskAdminVo.Profile toVo(ImRiskProfilePo source);

    RiskAdminVo.Association toVo(ImRiskAssociationPo source);

    RiskAdminVo.Punishment toVo(ImRiskPunishmentPo source);

    RiskAdminVo.FeatureRule toVo(ImRiskRulePo source);

    RiskAdminVo.Case toVo(ImRiskCasePo source);

    RiskAdminVo.Report toVo(ImReportPo source);

    RiskAdminVo.Evidence toVo(ImReportEvidencePo source);

    RiskAdminVo.Appeal toVo(ImRiskAppealPo source);
    ImRiskLoginRulePo toPo(RiskAdminRequest.SaveLoginRule source);
    ImRiskRateLimitRulePo toPo(RiskAdminRequest.SaveRateLimitRule source);
    ImRiskIpRulePo toPo(RiskAdminRequest.SaveIpRule source);
    ImRiskUserBanPo toPo(RiskAdminRequest.SaveUserBan source);

    ImRiskProfilePo toPo(RiskAdminRequest.SaveProfile source);

    ImRiskPunishmentPo toPo(RiskAdminRequest.SavePunishment source);

    ImRiskRulePo toPo(RiskAdminRequest.SaveFeatureRule source);

    default Page<RiskAdminVo.LoginRule> toLoginRulePage(Page<ImRiskLoginRulePo> source) { return mapPage(source, this::toVo); }

    default Page<RiskAdminVo.Event> toEventPage(Page<ImRiskEventPo> source) {
        return mapPage(source, this::toVo);
    }
    default Page<RiskAdminVo.RateLimitRule> toRateLimitRulePage(Page<ImRiskRateLimitRulePo> source) { return mapPage(source, this::toVo); }
    default Page<RiskAdminVo.IpRule> toIpRulePage(Page<ImRiskIpRulePo> source) { return mapPage(source, this::toVo); }
    default Page<RiskAdminVo.UserBan> toUserBanPage(Page<ImRiskUserBanPo> source) { return mapPage(source, this::toVo); }

    default Page<RiskAdminVo.Profile> toProfilePage(Page<ImRiskProfilePo> source) {
        return mapPage(source, this::toVo);
    }

    default Page<RiskAdminVo.Association> toAssociationPage(Page<ImRiskAssociationPo> source) {
        return mapPage(source, this::toVo);
    }

    default Page<RiskAdminVo.Punishment> toPunishmentPage(Page<ImRiskPunishmentPo> source) {
        return mapPage(source, this::toVo);
    }

    default Page<RiskAdminVo.FeatureRule> toFeatureRulePage(Page<ImRiskRulePo> source) {
        return mapPage(source, this::toVo);
    }

    default Page<RiskAdminVo.Case> toCasePage(Page<ImRiskCasePo> source) {
        return mapPage(source, this::toVo);
    }

    default Page<RiskAdminVo.Report> toReportPage(Page<ImReportPo> source) {
        return mapPage(source, this::toVo);
    }

    default Page<RiskAdminVo.Appeal> toAppealPage(Page<ImRiskAppealPo> source) {
        return mapPage(source, this::toVo);
    }

    private static <S, T> Page<T> mapPage(Page<S> source, java.util.function.Function<S, T> converter) {
        Page<T> target = new Page<>(source.getCurrent(), source.getSize(), source.getTotal());
        target.setPages(source.getPages());
        List<T> records = source.getRecords() == null ? List.of() : source.getRecords().stream().map(converter).toList();
        target.setRecords(records);
        return target;
    }
}
