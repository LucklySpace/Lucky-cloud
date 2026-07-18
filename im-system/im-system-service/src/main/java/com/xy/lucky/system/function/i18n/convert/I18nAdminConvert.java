package com.xy.lucky.system.function.i18n.convert;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.function.i18n.domain.ImI18nBundlePo;
import com.xy.lucky.system.function.i18n.domain.ImI18nLanguagePo;
import com.xy.lucky.system.function.i18n.domain.ImI18nMessagePo;
import com.xy.lucky.system.function.i18n.domain.ImI18nNamespacePo;
import com.xy.lucky.system.function.i18n.dto.I18nAdminRequest;
import com.xy.lucky.system.function.i18n.dto.I18nAdminVo;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface I18nAdminConvert {
    I18nAdminVo.Language toVo(ImI18nLanguagePo source);

    I18nAdminVo.Namespace toVo(ImI18nNamespacePo source);

    I18nAdminVo.Message toVo(ImI18nMessagePo source);

    I18nAdminVo.Bundle toVo(ImI18nBundlePo source);

    ImI18nLanguagePo toPo(I18nAdminRequest.SaveLanguage source);

    ImI18nNamespacePo toPo(I18nAdminRequest.SaveNamespace source);

    ImI18nMessagePo toPo(I18nAdminRequest.SaveMessage source);

    default Page<I18nAdminVo.Language> toLanguagePage(Page<ImI18nLanguagePo> source) {
        return mapPage(source, this::toVo);
    }

    default Page<I18nAdminVo.Namespace> toNamespacePage(Page<ImI18nNamespacePo> source) {
        return mapPage(source, this::toVo);
    }

    default Page<I18nAdminVo.Message> toMessagePage(Page<ImI18nMessagePo> source) {
        return mapPage(source, this::toVo);
    }

    default Page<I18nAdminVo.Bundle> toBundlePage(Page<ImI18nBundlePo> source) {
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
