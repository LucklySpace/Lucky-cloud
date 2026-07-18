package com.xy.lucky.system.function.livekit.convert;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.system.function.livekit.domain.ImLivekitRoomPo;
import com.xy.lucky.system.function.livekit.dto.LivekitAdminRequest;
import com.xy.lucky.system.function.livekit.dto.LivekitAdminVo;
import org.mapstruct.Mapper;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;

import java.util.List;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface LivekitAdminConvert {
    LivekitAdminVo.Room toVo(ImLivekitRoomPo source);

    ImLivekitRoomPo toPo(LivekitAdminRequest.SaveRoom source);

    default Page<LivekitAdminVo.Room> toRoomPage(Page<ImLivekitRoomPo> source) {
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
