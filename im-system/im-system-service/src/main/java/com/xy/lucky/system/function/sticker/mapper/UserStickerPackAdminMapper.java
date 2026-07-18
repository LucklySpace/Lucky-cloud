package com.xy.lucky.system.function.sticker.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xy.lucky.domain.po.ImUserStickerPackPo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface UserStickerPackAdminMapper extends BaseMapper<ImUserStickerPackPo> {

    @Select("select coalesce(max(sort), 0) from im_user_sticker_pack where user_id = #{userId}")
    Integer maxSort(Long userId);
}
