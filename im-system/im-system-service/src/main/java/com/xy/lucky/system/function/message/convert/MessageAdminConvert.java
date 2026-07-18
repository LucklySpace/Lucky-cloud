package com.xy.lucky.system.function.message.convert;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.domain.po.ImGroupMessagePo;
import com.xy.lucky.domain.po.ImOfflineMessagePo;
import com.xy.lucky.domain.po.ImOutboxPo;
import com.xy.lucky.domain.po.ImPrivateMessagePo;
import com.xy.lucky.domain.po.ImSessionPo;
import com.xy.lucky.system.function.message.dto.MessageAdminVo;
import org.mapstruct.Mapper;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;

import java.util.List;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface MessageAdminConvert {

    MessageAdminVo.PrivateMessage toVo(ImPrivateMessagePo source);

    MessageAdminVo.GroupMessage toVo(ImGroupMessagePo source);

    MessageAdminVo.Session toVo(ImSessionPo source);

    MessageAdminVo.OfflineMessage toVo(ImOfflineMessagePo source);

    MessageAdminVo.Outbox toVo(ImOutboxPo source);

    default Page<MessageAdminVo.PrivateMessage> toPrivatePage(Page<ImPrivateMessagePo> source) {
        return mapPage(source, this::toVo);
    }

    default Page<MessageAdminVo.GroupMessage> toGroupPage(Page<ImGroupMessagePo> source) {
        return mapPage(source, this::toVo);
    }

    default Page<MessageAdminVo.Session> toSessionPage(Page<ImSessionPo> source) {
        return mapPage(source, this::toVo);
    }

    default Page<MessageAdminVo.OfflineMessage> toOfflinePage(Page<ImOfflineMessagePo> source) {
        return mapPage(source, this::toVo);
    }

    default Page<MessageAdminVo.Outbox> toOutboxPage(Page<ImOutboxPo> source) {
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
