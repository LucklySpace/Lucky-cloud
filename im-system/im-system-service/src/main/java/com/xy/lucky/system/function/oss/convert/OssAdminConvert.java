package com.xy.lucky.system.function.oss.convert;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.function.oss.domain.ImOssFileImagePo;
import com.xy.lucky.system.function.oss.domain.ImOssFilePo;
import com.xy.lucky.system.function.oss.dto.OssAdminVo;
import org.mapstruct.Mapper;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;

import java.util.List;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface OssAdminConvert {

    OssAdminVo.File toVo(ImOssFilePo source);

    OssAdminVo.Image toVo(ImOssFileImagePo source);

    default Page<OssAdminVo.File> toFilePage(Page<ImOssFilePo> source) {
        return mapPage(source, this::toVo);
    }

    default Page<OssAdminVo.Image> toImagePage(Page<ImOssFileImagePo> source) {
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
