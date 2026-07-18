package com.xy.lucky.database.web.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xy.lucky.domain.po.ImUserStickerPackPo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface ImUserStickerPackMapper extends BaseMapper<ImUserStickerPackPo> {

    /** 用户收藏包当前最大 sort，无则 0 */
    @Select("select coalesce(max(sort), 0) from im_user_sticker_pack where user_id = #{userId}")
    int findMaxSortByUser(@Param("userId") Long userId);
}
