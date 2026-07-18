package com.xy.lucky.database.web.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xy.lucky.domain.po.ImFriendBlacklistPo;
import org.apache.ibatis.annotations.Mapper;

/**
 * 好友黑名单 Mapper。查询均为简单条件，直接用 Wrapper，无需 XML。
 */
@Mapper
public interface ImFriendBlacklistMapper extends BaseMapper<ImFriendBlacklistPo> {
}
