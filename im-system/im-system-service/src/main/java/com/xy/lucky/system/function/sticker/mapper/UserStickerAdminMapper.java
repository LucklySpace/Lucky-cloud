package com.xy.lucky.system.function.sticker.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xy.lucky.domain.po.ImUserStickerPo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface UserStickerAdminMapper extends BaseMapper<ImUserStickerPo> {

    @Select("select coalesce(max(sort), 0) from im_user_sticker where user_id = #{userId}")
    Integer maxSort(Long userId);
}
