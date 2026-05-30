package com.xy.lucky.database.web.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xy.lucky.domain.po.ImAuthTokenPo;
import org.apache.ibatis.annotations.Mapper;

/**
 * 用户Token Mapper。
 */
@Mapper
public interface ImAuthTokenMapper extends BaseMapper<ImAuthTokenPo> {
}
