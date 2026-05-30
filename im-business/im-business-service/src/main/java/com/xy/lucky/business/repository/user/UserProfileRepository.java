package com.xy.lucky.business.repository.user;

import com.xy.lucky.domain.po.ImUserDataPo;

import java.util.List;

/**
 * 用户资料持久化网关（User Profile）。
 *
 * <p>对应 IM 中的用户展示资料维度（昵称、头像等），与认证账号表解耦。
 */
public interface UserProfileRepository {

    /**
     * 按主键查询单条用户资料。
     *
     * @param userId 用户 ID，不可为 null
     * @return 不存在时返回 null
     */
    ImUserDataPo findByUserId(Long userId);

    /**
     * 批量按用户 ID 查询资料，用于好友列表、群成员列表等聚合场景。
     *
     * @param userIds 用户 ID 列表，允许为空列表
     * @return 可能为 null（与 RPC 实现一致），调用方需兜底
     */
    List<ImUserDataPo> findByUserIds(List<Long> userIds);

    /**
     * 新增用户资料行。
     *
     * @param po 持久化对象
     * @return true 表示 RPC 侧返回成功
     */
    boolean create(ImUserDataPo po);

    /**
     * 按主键更新用户资料（部分字段更新依赖 PO 非空字段）。
     *
     * @param po 持久化对象
     * @return true 表示至少更新成功（语义以 Dubbo 实现为准）
     */
    boolean modify(ImUserDataPo po);

    /**
     * 按用户 ID 删除资料。
     *
     * @param userId 用户 ID
     * @return true 表示删除成功
     */
    boolean removeByUserId(Long userId);
}
