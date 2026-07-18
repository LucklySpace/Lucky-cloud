package com.xy.lucky.business.domain.mapper;

import com.xy.lucky.business.api.vo.sticker.StickerPackVo;
import com.xy.lucky.business.api.vo.sticker.StickerRespVo;
import com.xy.lucky.business.api.vo.sticker.StickerVo;
import com.xy.lucky.business.api.vo.sticker.UserStickerVo;
import com.xy.lucky.domain.po.ImUserStickerPo;
import com.xy.lucky.domain.po.StickerPackPo;
import com.xy.lucky.domain.po.StickerPo;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/**
 * 表情包/表情 VO 映射（源 PO 迁至 im-database-domain 后，映射目标改为 com.xy.lucky.domain.po.*）。
 */
@Mapper(componentModel = "spring")
public interface StickerVoMapper {

    @Mapping(target = "packId", source = "id")
    StickerPackVo toVo(StickerPackPo entity);

    @Mapping(target = "packId", source = "id")
    StickerRespVo toRespVo(StickerPackPo entity);

    @Mapping(target = "stickerId", source = "id")
    StickerVo toVo(StickerPo entity);

    UserStickerVo toVo(ImUserStickerPo entity);
}
