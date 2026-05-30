package com.xy.lucky.rpc.api.database.friend;

import com.xy.lucky.domain.po.ImFriendshipPo;

import java.util.List;

/**
 * 好友关系Dubbo服务接口
 */
public interface ImFriendshipDubboService {

    /**
     * 根据时间序列查询好友
     *
     * @param userId          用户id
     * @param minUpdateTimeMs 最小更新时间（UTC 毫秒）
     * @return 用户好友信息列表
     */
    List<ImFriendshipPo> queryList(Long userId, Long minUpdateTimeMs);

    /**
     * 根据用户和好友id查询
     *
     * @param userId   用户ID
     * @param friendId 好友ID
     * @return 好友关系信息
     */
    ImFriendshipPo queryOne(Long userId, Long friendId);

    /**
     * 批量查询好友关系
     *
     * @param userId    用户ID
     * @param friendIds 好友ID列表
     * @return 好友关系列表
     */
    List<ImFriendshipPo> queryListByIds(Long userId, List<Long> friendIds);


    /**
     * 保存好友关系
     *
     * @param friendship 好友关系信息
     * @return 是否保存成功
     */
    Boolean create(ImFriendshipPo friendship);

    /**
     * 更新好友关系
     *
     * @param friendship 好友关系信息
     * @return 是否保存成功
     */
    Boolean modify(ImFriendshipPo friendship);

    /**
     * 删除好友关系
     *
     * @param userId   用户ID
     * @param friendId 好友ID
     * @return 是否删除成功
     */
    Boolean removeOne(Long userId, Long friendId);
}
