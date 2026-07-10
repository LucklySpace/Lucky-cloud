package com.xy.lucky.rpc.api.database.offline;

import com.xy.lucky.domain.po.ImOfflineMessagePo;

import java.time.LocalDateTime;
import java.util.List;

public interface ImOfflineMessageDubboService {

    Boolean create(ImOfflineMessagePo offlineMessagePo);

    Boolean createBatch(List<ImOfflineMessagePo> list);

    List<ImOfflineMessagePo> pullAndRemoveByUserId(Long userId, Integer limit, LocalDateTime nowTime);

    List<ImOfflineMessagePo> claimByUserId(Long userId, Integer limit, LocalDateTime nowTime,
                                           String lockToken, LocalDateTime lockedUntil);

    Boolean ackByIds(Long userId, List<Long> ids, String lockToken);

    Boolean ackByUserMessageIds(Long userId, List<Long> messageIds);
}
