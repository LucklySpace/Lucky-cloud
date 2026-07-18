package com.xy.lucky.system.function.leaf.convert;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.function.leaf.domain.IdMetaInfoPo;
import com.xy.lucky.system.function.leaf.dto.LeafSegmentSaveRequest;
import com.xy.lucky.system.function.leaf.dto.LeafSegmentVo;
import org.mapstruct.Mapper;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;

import java.util.List;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface LeafAdminConvert {

    LeafSegmentVo toVo(IdMetaInfoPo source);

    IdMetaInfoPo toPo(LeafSegmentSaveRequest source);

    default Page<LeafSegmentVo> toPage(Page<IdMetaInfoPo> source) {
        Page<LeafSegmentVo> target = new Page<>(source.getCurrent(), source.getSize(), source.getTotal());
        target.setPages(source.getPages());
        List<LeafSegmentVo> records = source.getRecords() == null ? List.of() : source.getRecords().stream().map(this::toVo).toList();
        target.setRecords(records);
        return target;
    }
}
