package com.xy.lucky.push.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.xy.lucky.push.api.dto.PushTaskPageQuery;
import com.xy.lucky.push.api.vo.PushTaskVo;
import com.xy.lucky.push.domain.PushTaskPo;
import com.xy.lucky.rpc.api.push.dto.OfflinePushCommand;
import com.xy.lucky.rpc.api.push.dto.PushSendResult;
import com.xy.lucky.rpc.api.push.enums.PushCategory;

/**
 * 离线推送任务服务。
 *
 * <p>负责任务入库、异步投递、重试扫描与后台任务查询。</p>
 */
public interface PushTaskService {

    PushSendResult enqueueOffline(OfflinePushCommand command);

    /**
     * 统一通知中心 PUSH 渠道入口：以最小要素直接入队一条推送，复用离线推送的
     * 去重 / 落库 / 扇出 / 重试全链路（内部构造 {@link OfflinePushCommand} 委托 {@link #enqueueOffline}）。
     *
     * @param receiverId 接收者用户 ID
     * @param title      标题（可空，落 PushTaskPo.title）
     * @param body       正文（可空）
     * @param category   分类（可空则按 MESSAGE）
     */
    PushSendResult enqueueDirect(String receiverId, String title, String body, PushCategory category);

    IPage<PushTaskVo> pageTasks(PushTaskPageQuery query);

    void dispatchAsync(PushTaskPo task);

    int dispatchDueRetries();
}
