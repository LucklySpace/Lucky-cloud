package com.xy.lucky.database.web.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xy.lucky.domain.po.ImSessionReadCursorPo;
import org.apache.ibatis.annotations.Mapper;

/**
 * 会话已读游标 Mapper。
 */
@Mapper
public interface ImSessionReadCursorMapper extends BaseMapper<ImSessionReadCursorPo> {
}

