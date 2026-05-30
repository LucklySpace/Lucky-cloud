package com.xy.lucky.rpc.api.database.group;

import com.xy.lucky.domain.po.ImGroupPo;

import java.util.List;

/**
 * 群组Dubbo服务接口
 */
public interface ImGroupDubboService {

    /**
     * 获取群列表
     *
     * @param userId 用户ID
     * @return 群列表
     */
    List<ImGroupPo> queryList(Long userId);

    /**
     * 按群ID列表批量获取群信息
     *
     * @param groupIdList 群ID列表
     * @return 群信息列表
     */
    List<ImGroupPo> queryListByIds(List<Long> groupIdList);

    /**
     * 获取群信息
     *
     * @param groupId 群ID
     * @return 群信息
     */
    ImGroupPo queryOne(Long groupId);

    /**
     * 插入群信息
     *
     * @param groupPo 群信息
     * @return 是否成功
     */
    Boolean create(ImGroupPo groupPo);

    /**
     * 更新群信息
     *
     * @param groupPo 群信息
     * @return 是否成功
     */
    Boolean modify(ImGroupPo groupPo);


    /**
     * 批量插入群信息
     *
     * @param list 群信息列表
     * @return 是否成功
     */
    Boolean createBatch(List<ImGroupPo> list);

    /**
     * 删除群信息
     *
     * @param groupId 群ID
     * @return 是否成功
     */
    Boolean removeOne(Long groupId);
}
