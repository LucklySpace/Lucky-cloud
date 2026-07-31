package com.xy.lucky.business.repository.user;

import com.xy.lucky.domain.po.ImUserDataPo;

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
