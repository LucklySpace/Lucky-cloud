package com.xy.lucky.rpc.api.database.group;

import com.xy.lucky.domain.po.ImGroupNoticePo;

import java.util.List;

/**
 * 群公告 Dubbo 服务接口。
 */
public interface ImGroupNoticeDubboService {

    /**
     * 按群查询公告列表。
     *
     * @param groupId 群 ID
     * @return 公告列表
     */
    List<ImGroupNoticePo> queryList(Long groupId);

    /**
     * 按主键查询公告。
     *
     * @param id 公告主键 ID
     * @return 公告
     */
    ImGroupNoticePo queryOne(Long id);

    /**
     * 查询群当前置顶公告。
     *
     * @param groupId 群 ID
     * @return 置顶公告
     */
    ImGroupNoticePo queryTopOne(Long groupId);

    /**
     * 批量查询各群当前置顶公告（每个群最多一条）。
     */
    List<ImGroupNoticePo> queryTopByGroupIds(List<Long> groupIds);

    /**
     * 创建公告。
     *
     * @param noticePo 公告
     * @return 是否成功
     */
    Boolean create(ImGroupNoticePo noticePo);

    /**
     * 更新公告。
     *
     * @param noticePo 公告
     * @return 是否成功
     */
    Boolean modify(ImGroupNoticePo noticePo);

    /**
     * 删除公告。
     *
     * @param id 公告主键 ID
     * @return 是否成功
     */
    Boolean removeOne(Long id);
}
