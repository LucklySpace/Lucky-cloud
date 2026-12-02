package com.xy.lucky.rpc.api.database.group;

import com.xy.lucky.domain.po.ImGroupInviteRequestPo;

import java.util.List;

public interface ImGroupInviteRequestDubboService {

    /**
     * 查询群申请列表
     *
     * @param groupId          群ID
     * @param status           状态（可选）
     * @param minUpdateTimeMs  最小更新时间（UTC 毫秒，可选）
     */
    List<ImGroupInviteRequestPo> queryList(Long groupId, Short status, Long minUpdateTimeMs);

    /**
     * 查询单个群申请
     *
     * @param applyId 申请单号
     */
    ImGroupInviteRequestPo queryOne(Long applyId);

    /**
     * 创建群申请
     */
    Boolean create(ImGroupInviteRequestPo imGroupInviteRequestPo);

    /**
     * 批量创建群申请
     */
    Boolean createBatch(List<ImGroupInviteRequestPo> requests);

    /**
     * 更新群申请
     */
    Boolean modify(ImGroupInviteRequestPo imGroupInviteRequestPo);

    /**
     * 删除群申请
     */
    Boolean removeOne(Long id);

    /**
     * 批量把某群「待处理」申请置为目标状态（群解散时一次性拒绝所有 pending 申请）。
     *
     * @param groupId    群ID
     * @param toStatus   目标状态（如 2 已拒绝）
     * @param operatorId 处理人
     * @return 受影响行数
     */
    Integer modifyPendingStatusByGroup(Long groupId, Short toStatus, Long operatorId);
}
