package com.xy.lucky.system.function.content.convert;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.function.content.domain.ImSensitiveWordPo;
import com.xy.lucky.system.function.content.domain.ImSensitiveWordTypePo;
import com.xy.lucky.system.function.content.dto.SensitiveWordAdminRequest;
import com.xy.lucky.system.function.content.dto.SensitiveWordAdminVo;
import org.mapstruct.Mapper;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;

import java.util.List;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface SensitiveWordAdminConvert {

    SensitiveWordAdminVo.Word toVo(ImSensitiveWordPo source);

    SensitiveWordAdminVo.Type toVo(ImSensitiveWordTypePo source);

    ImSensitiveWordPo toPo(SensitiveWordAdminRequest.SaveWord source);

    ImSensitiveWordTypePo toPo(SensitiveWordAdminRequest.SaveType source);

    default Page<SensitiveWordAdminVo.Word> toWordPage(Page<ImSensitiveWordPo> source) {
        return mapPage(source, this::toVo);
    }

    default Page<SensitiveWordAdminVo.Type> toTypePage(Page<ImSensitiveWordTypePo> source) {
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
