package com.xy.lucky.rpc.api.database.session;

import com.xy.lucky.domain.po.ImSessionReadCursorPo;

import java.util.List;

public interface ImSessionReadCursorDubboService {

    ImSessionReadCursorPo queryOne(Long id);

    ImSessionReadCursorPo queryOneByUserAndSession(Long userId, Long sessionId);

    List<ImSessionReadCursorPo> queryListByUserId(Long userId);

    Boolean create(ImSessionReadCursorPo cursorPo);

    Boolean createOrModify(ImSessionReadCursorPo cursorPo);

    Boolean removeOne(Long id);
}

