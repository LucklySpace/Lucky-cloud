package com.xy.lucky.rpc.api.database.notice;

import com.xy.lucky.domain.po.ImSystemNoticeUserPo;

import java.util.List;

public interface ImSystemNoticeUserDubboService {

    ImSystemNoticeUserPo queryOne(Long id);

    List<ImSystemNoticeUserPo> queryListByUserId(Long userId, Short readStatus);

    Boolean create(ImSystemNoticeUserPo noticeUserPo);

    Boolean createBatch(List<ImSystemNoticeUserPo> noticeUserPoList);

    Boolean modify(ImSystemNoticeUserPo noticeUserPo);

    Boolean removeOne(Long id);
}

