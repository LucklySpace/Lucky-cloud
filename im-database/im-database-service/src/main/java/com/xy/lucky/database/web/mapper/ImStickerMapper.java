package com.xy.lucky.database.web.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xy.lucky.domain.po.StickerPo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface ImStickerMapper extends BaseMapper<StickerPo> {

    /** 包内当前最大 sort（原 JPA @Query findMaxSortByPackId），无则 0 */
    @Select("select coalesce(max(sort), 0) from im_sticker where pack_id = #{packId}")
    int findMaxSortByPackId(@Param("packId") String packId);
}
