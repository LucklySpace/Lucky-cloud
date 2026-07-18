package com.xy.lucky.system.function.sticker.convert;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.domain.po.ImUserStickerPackPo;
import com.xy.lucky.domain.po.ImUserStickerPo;
import com.xy.lucky.domain.po.StickerPackPo;
import com.xy.lucky.domain.po.StickerPo;
import com.xy.lucky.system.function.sticker.dto.StickerAdminRequest;
import com.xy.lucky.system.function.sticker.dto.StickerAdminVo;
import org.mapstruct.Mapper;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;

import java.util.List;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface StickerAdminConvert {
    StickerAdminVo.Pack toVo(StickerPackPo source);

    StickerAdminVo.Item toVo(StickerPo source);

    StickerPackPo toPo(StickerAdminRequest.SavePack source);

    StickerPo toPo(StickerAdminRequest.SaveItem source);

    StickerAdminVo.UserSticker toVo(ImUserStickerPo source);

    StickerAdminVo.UserStickerPack toVo(ImUserStickerPackPo source);

    ImUserStickerPo toPo(StickerAdminRequest.SaveUserSticker source);

    ImUserStickerPackPo toPo(StickerAdminRequest.SaveUserStickerPack source);

    default Page<StickerAdminVo.Pack> toPackPage(Page<StickerPackPo> source) {
        return mapPage(source, this::toVo);
    }

    default Page<StickerAdminVo.Item> toItemPage(Page<StickerPo> source) {
        return mapPage(source, this::toVo);
    }

    default Page<StickerAdminVo.UserSticker> toUserStickerPage(Page<ImUserStickerPo> source) {
        return mapPage(source, this::toVo);
    }

    default Page<StickerAdminVo.UserStickerPack> toUserStickerPackPage(Page<ImUserStickerPackPo> source) {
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
