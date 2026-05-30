package com.xy.lucky.rpc.api.database.notice;

import com.xy.lucky.domain.po.ImSystemNoticePo;

import java.util.List;

public interface ImSystemNoticeDubboService {

    ImSystemNoticePo queryOne(Long noticeId);

    List<ImSystemNoticePo> queryListByIds(List<Long> noticeIds);

    Boolean create(ImSystemNoticePo noticePo);

    Boolean createBatch(List<ImSystemNoticePo> noticePoList);

    Boolean modify(ImSystemNoticePo noticePo);

    Boolean removeOne(Long noticeId);
}

