package com.xy.lucky.database.web.mapper;


import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xy.lucky.domain.po.ImMessagePo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 群消息 Mapper。
 */
@Mapper
public interface ImGroupMessageMapper extends BaseMapper<ImMessagePo> {

    List<ImMessagePo> selectBySession(@Param("sessionId") Long sessionId,
                                      @Param("minSequence") Long minSequence,
                                      @Param("limit") Integer limit);

    Long selectMaxSequenceBySession(@Param("sessionId") Long sessionId);

}


