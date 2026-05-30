package com.xy.lucky.database.web.mapper;


import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xy.lucky.domain.po.ImFriendshipPo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 好友关系 Mapper。
 */
@Mapper
public interface ImFriendshipMapper extends BaseMapper<ImFriendshipPo> {

    List<ImFriendshipPo> selectFriendList(@Param("userId") Long userId, @Param("minUpdateTime") LocalDateTime minUpdateTime);
}



