package com.xy.lucky.database.web.mapper;


import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xy.lucky.domain.po.ImMessagePo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 单聊 Mapper。
 */
@Mapper
public interface ImSingleMessageMapper extends BaseMapper<ImMessagePo> {

    List<ImMessagePo> selectBySession(@Param("sessionId") Long sessionId,
                                      @Param("minSequence") Long minSequence,
                                      @Param("limit") Integer limit);

    Long selectMaxSequenceBySession(@Param("sessionId") Long sessionId);
}


