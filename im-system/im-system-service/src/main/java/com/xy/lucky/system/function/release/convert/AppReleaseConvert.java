package com.xy.lucky.system.function.release.convert;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.function.release.domain.ImAppPo;
import com.xy.lucky.system.function.release.domain.ImAppReleaseAssetPo;
import com.xy.lucky.system.function.release.domain.ImAppReleasePo;
import com.xy.lucky.system.function.release.dto.AppReleaseRequest;
import com.xy.lucky.system.function.release.dto.AppReleaseVo;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface AppReleaseConvert {
    AppReleaseVo.App toVo(ImAppPo source);

    AppReleaseVo.Release toVo(ImAppReleasePo source);

    AppReleaseVo.Asset toVo(ImAppReleaseAssetPo source);

    ImAppPo toPo(AppReleaseRequest.SaveApp source);

    ImAppReleasePo toPo(AppReleaseRequest.SaveRelease source);

    ImAppReleaseAssetPo toPo(AppReleaseRequest.SaveAsset source);

    default Page<AppReleaseVo.App> toAppPage(Page<ImAppPo> source) {
        return mapPage(source, this::toVo);
    }

    default Page<AppReleaseVo.Release> toReleasePage(Page<ImAppReleasePo> source) {
        return mapPage(source, this::toVo);
    }

    default Page<AppReleaseVo.Asset> toAssetPage(Page<ImAppReleaseAssetPo> source) {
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
