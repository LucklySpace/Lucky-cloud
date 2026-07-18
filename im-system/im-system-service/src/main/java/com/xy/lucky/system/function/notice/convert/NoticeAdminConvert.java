package com.xy.lucky.system.function.notice.convert;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.domain.po.ImSystemMessagePo;
import com.xy.lucky.domain.po.ImSystemNoticePo;
import com.xy.lucky.domain.po.ImSystemNoticeUserPo;
import com.xy.lucky.system.function.notice.dto.NoticeAdminRequest;
import com.xy.lucky.system.function.notice.dto.NoticeAdminVo;
import org.mapstruct.Mapper;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;

import java.util.List;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface NoticeAdminConvert {
    NoticeAdminVo.Notice toVo(ImSystemNoticePo source);

    NoticeAdminVo.Receipt toVo(ImSystemNoticeUserPo source);

    NoticeAdminVo.SystemMessage toVo(ImSystemMessagePo source);

    ImSystemNoticePo toPo(NoticeAdminRequest.SaveNotice source);

    ImSystemMessagePo toPo(NoticeAdminRequest.SaveSystemMessage source);

    default Page<NoticeAdminVo.Notice> toNoticePage(Page<ImSystemNoticePo> source) {
        return mapPage(source, this::toVo);
    }

    default Page<NoticeAdminVo.Receipt> toReceiptPage(Page<ImSystemNoticeUserPo> source) {
        return mapPage(source, this::toVo);
    }

    default Page<NoticeAdminVo.SystemMessage> toSystemMessagePage(Page<ImSystemMessagePo> source) {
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
