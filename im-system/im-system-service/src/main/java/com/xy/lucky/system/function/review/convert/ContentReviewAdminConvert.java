package com.xy.lucky.system.function.review.convert;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.function.review.domain.ImContentReviewTaskPo;
import com.xy.lucky.system.function.review.dto.ContentReviewAdminRequest;
import com.xy.lucky.system.function.review.dto.ContentReviewAdminVo;
import org.mapstruct.Mapper;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;

import java.util.List;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface ContentReviewAdminConvert {
    ContentReviewAdminVo.Task toVo(ImContentReviewTaskPo source);

    ImContentReviewTaskPo toPo(ContentReviewAdminRequest.SaveTask source);

    default Page<ContentReviewAdminVo.Task> toTaskPage(Page<ImContentReviewTaskPo> source) {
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
