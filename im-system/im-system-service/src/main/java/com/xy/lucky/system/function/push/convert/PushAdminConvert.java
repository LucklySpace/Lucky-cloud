package com.xy.lucky.system.function.push.convert;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.function.push.domain.ImPushAttemptPo;
import com.xy.lucky.system.function.push.domain.ImPushDevicePo;
import com.xy.lucky.system.function.push.domain.ImPushPreferencePo;
import com.xy.lucky.system.function.push.domain.ImPushTaskPo;
import com.xy.lucky.system.function.push.domain.ImPushTemplatePo;
import com.xy.lucky.system.function.push.dto.PushAdminRequest;
import com.xy.lucky.system.function.push.dto.PushAdminVo;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface PushAdminConvert {
    @Mapping(target = "tokenMask", expression = "java(PushAdminMasking.longText(source.getToken()))")
    PushAdminVo.Device toVo(ImPushDevicePo source);

    PushAdminVo.Task toVo(ImPushTaskPo source);

    PushAdminVo.Attempt toVo(ImPushAttemptPo source);

    PushAdminVo.Template toVo(ImPushTemplatePo source);

    PushAdminVo.Preference toVo(ImPushPreferencePo source);

    ImPushTemplatePo toPo(PushAdminRequest.SaveTemplate source);

    ImPushTemplatePo toPo(PushAdminRequest.TemplateImportItem source);

    ImPushPreferencePo toPo(PushAdminRequest.SavePreference source);

    default Page<PushAdminVo.Device> toDevicePage(Page<ImPushDevicePo> source) {
        return mapPage(source, this::toVo);
    }

    default Page<PushAdminVo.Task> toTaskPage(Page<ImPushTaskPo> source) {
        return mapPage(source, this::toVo);
    }

    default Page<PushAdminVo.Attempt> toAttemptPage(Page<ImPushAttemptPo> source) {
        return mapPage(source, this::toVo);
    }

    default Page<PushAdminVo.Template> toTemplatePage(Page<ImPushTemplatePo> source) {
        return mapPage(source, this::toVo);
    }

    default Page<PushAdminVo.Preference> toPreferencePage(Page<ImPushPreferencePo> source) {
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
