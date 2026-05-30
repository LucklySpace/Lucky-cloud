package com.xy.lucky.rpc.api.database.friend;

import com.xy.lucky.domain.po.ImFriendshipRequestPo;

import java.util.List;

/**
 * 好友关系Dubbo服务接口
 */
public interface ImFriendshipRequestDubboService {

    /**
     * 请求好友列表
     *
     * @param targetId        目标用户ID（被申请人）
     * @param minUpdateTimeMs 最小更新时间（UTC 毫秒）
     * @return 好友请求列表
     */
    List<ImFriendshipRequestPo> queryList(Long targetId, Long minUpdateTimeMs);

    /**
     * 获取好友请求
     *
     * @param applyId 申请单号
     * @return 好友请求信息
     */
    ImFriendshipRequestPo queryOne(Long applyId);

    /**
     * 添加好友请求
     *
     * @param request 好友请求信息
     */
    Boolean create(ImFriendshipRequestPo request);

    /**
     * 更新好友请求
     *
     * @param request 好友请求信息
     */
    Boolean modify(ImFriendshipRequestPo request);

    /**
     * 删除好友请求
     *
     * @param id 主键ID
     */
    Boolean removeOne(Long id);

    /**
     * 更新好友请求状态
     *
     * @param applyId 申请单号
     * @param status  状态
     */
    Boolean modifyStatus(Long applyId, Short status);

}
