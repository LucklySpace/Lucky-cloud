package com.xy.lucky.system.function.call.convert;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.domain.po.ImCallParticipantPo;
import com.xy.lucky.domain.po.ImCallRecordPo;
import com.xy.lucky.system.function.call.dto.CallAdminVo;
import org.mapstruct.Mapper;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;

import java.util.List;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface CallAdminConvert {

    CallAdminVo.Record toVo(ImCallRecordPo source);

    CallAdminVo.Participant toVo(ImCallParticipantPo source);

    default Page<CallAdminVo.Record> toRecordPage(Page<ImCallRecordPo> source) {
        Page<CallAdminVo.Record> target = new Page<>(source.getCurrent(), source.getSize(), source.getTotal());
        target.setPages(source.getPages());
        List<CallAdminVo.Record> records = source.getRecords() == null ? List.of() : source.getRecords().stream().map(this::toVo).toList();
        target.setRecords(records);
        return target;
    }

    default Page<CallAdminVo.Participant> toParticipantPage(Page<ImCallParticipantPo> source) {
        Page<CallAdminVo.Participant> target = new Page<>(source.getCurrent(), source.getSize(), source.getTotal());
        target.setPages(source.getPages());
        List<CallAdminVo.Participant> records = source.getRecords() == null ? List.of() : source.getRecords().stream().map(this::toVo).toList();
        target.setRecords(records);
        return target;
    }
}
