package com.xy.lucky.database.web.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xy.lucky.domain.po.ImPrivateMessagePo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 私聊消息 Mapper。
 */
@Mapper
public interface ImPrivateMessageMapper extends BaseMapper<ImPrivateMessagePo> {

    List<ImPrivateMessagePo> selectBySession(@Param("sessionId") Long sessionId,
                                            @Param("minSequence") Long minSequence,
                                            @Param("limit") Integer limit);

    Long selectMaxSequenceBySession(@Param("sessionId") Long sessionId);

    ImPrivateMessagePo selectBySenderRequest(@Param("fromId") Long fromId,
                                             @Param("messageTempId") String messageTempId);

    int insertIgnoreDuplicateMessageId(ImPrivateMessagePo messagePo);

    int insertIgnoreDuplicateRequest(ImPrivateMessagePo messagePo);
}
