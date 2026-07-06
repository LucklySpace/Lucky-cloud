package com.xy.lucky.rpc.api.database.group;

import com.xy.lucky.domain.po.ImGroupExtPo;

import java.util.List;

/**
 * 群扩展配置 Dubbo 服务接口。
 */
public interface ImGroupExtDubboService {

    /**
     * 根据群 ID 查询扩展配置。
     *
     * @param groupId 群 ID
     * @return 群扩展配置
     */
    ImGroupExtPo queryOne(Long groupId);

    /**
     * 按群 ID 批量查询扩展配置。
     */
    List<ImGroupExtPo> queryByGroupIds(List<Long> groupIds);

    /**
     * 创建群扩展配置。
     *
     * @param groupExtPo 群扩展配置
     * @return 是否成功
     */
    Boolean create(ImGroupExtPo groupExtPo);

    /**
     * 创建或更新群扩展配置。
     *
     * @param groupExtPo 群扩展配置
     * @return 是否成功
     */
    Boolean createOrModify(ImGroupExtPo groupExtPo);

    /**
     * 更新群扩展配置。
     *
     * @param groupExtPo 群扩展配置
     * @return 是否成功
     */
    Boolean modify(ImGroupExtPo groupExtPo);

    /**
     * 删除群扩展配置。
     *
     * @param groupId 群 ID
     * @return 是否成功
     */
    Boolean removeOne(Long groupId);
}
