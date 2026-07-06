package com.xy.lucky.database.web.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xy.lucky.domain.po.ImSystemMessagePo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 系统消息 Mapper。
 */
@Mapper
public interface ImSystemMessageMapper extends BaseMapper<ImSystemMessagePo> {

    List<ImSystemMessagePo> selectByToUser(@Param("toUserId") Long toUserId,
                                            @Param("minSequence") Long minSequence,
                                            @Param("limit") Integer limit);

    Long selectMaxSequenceByToUser(@Param("toUserId") Long toUserId);
}
