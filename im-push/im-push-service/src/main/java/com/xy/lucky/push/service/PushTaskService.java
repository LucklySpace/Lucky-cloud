package com.xy.lucky.push.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.xy.lucky.push.api.dto.PushTaskPageQuery;
import com.xy.lucky.push.api.vo.PushTaskVo;
import com.xy.lucky.push.domain.PushTaskPo;
import com.xy.lucky.rpc.api.push.dto.OfflinePushCommand;
import com.xy.lucky.rpc.api.push.dto.PushSendResult;

/**
 * 离线推送任务服务。
 *
 * <p>负责任务入库、异步投递、重试扫描与后台任务查询。</p>
 */
public interface PushTaskService {

    PushSendResult enqueueOffline(OfflinePushCommand command);

    IPage<PushTaskVo> pageTasks(PushTaskPageQuery query);

    void dispatchAsync(PushTaskPo task);

    int dispatchDueRetries();
}
