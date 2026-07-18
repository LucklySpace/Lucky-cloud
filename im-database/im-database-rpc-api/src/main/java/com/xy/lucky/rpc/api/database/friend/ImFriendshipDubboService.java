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
     * <p>注意：走 {@code updateById}，在全局 {@code field-strategy: NOT_EMPTY} 下
     * null/"" 字段会被跳过，只能用于「设值」不能用于「清空」。清空语义见
     * {@link #updateRemark(Long, Long, String)}。
     *
     * @param friendship 好友关系信息
     * @return 是否保存成功
     */
    Boolean modify(ImFriendshipPo friendship);

    /**
     * 更新好友备注（私有，仅 userId 本人可见）。
     *
     * <p>单独成方法而非复用 {@link #modify}：全局 {@code field-strategy: NOT_EMPTY} 会让
     * {@code updateById} 跳过 null/"" 字段，导致「清空备注」写不进去。本方法用显式
     * {@code lambdaUpdate().set(...)} 绕过 field-strategy，null 会真正落库为 NULL；
     * 同时只触碰 remark 一列，不会误伤并发写入的其它字段。
     *
     * @param userId   用户ID
     * @param friendId 好友ID
     * @param remark   备注内容；null 表示清空备注
     * @return 是否更新成功（关系不存在时为 false）
     */
    Boolean updateRemark(Long userId, Long friendId, String remark);

    /**
     * 删除好友关系
     *
     * @param userId   用户ID
     * @param friendId 好友ID
     * @return 是否删除成功
     */
    Boolean removeOne(Long userId, Long friendId);
}
