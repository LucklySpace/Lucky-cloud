package com.xy.lucky.rpc.api.database.session;

import com.xy.lucky.domain.po.ImSessionPo;

import java.util.List;

public interface ImSessionDubboService {

    ImSessionPo queryOne(Long sessionId);

    List<ImSessionPo> queryListByIds(List<Long> sessionIds);

    /**
     * 单聊：按双方用户ID获取会话（userA/userB 不要求有序）
     */
    ImSessionPo queryOneBySingleUsers(Long userAId, Long userBId);

    /**
     * 群聊：按群ID获取会话
     */
    ImSessionPo queryOneByGroupId(Long groupId);

    Boolean create(ImSessionPo sessionPo);

    Boolean createBatch(List<ImSessionPo> sessionPoList);

    Boolean modify(ImSessionPo sessionPo);

    Boolean removeOne(Long sessionId);
}
