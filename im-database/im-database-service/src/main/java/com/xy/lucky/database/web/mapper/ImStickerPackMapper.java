package com.xy.lucky.database.web.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xy.lucky.domain.po.StickerPackPo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface ImStickerPackMapper extends BaseMapper<StickerPackPo> {

    /** 热度自增（原 JPA @Query incrementHeatById） */
    @Update("update im_sticker_pack set heat = heat + #{delta}, update_time = CURRENT_TIMESTAMP(3) where id = #{id}")
    int incrementHeat(@Param("id") String id, @Param("delta") long delta);
}
