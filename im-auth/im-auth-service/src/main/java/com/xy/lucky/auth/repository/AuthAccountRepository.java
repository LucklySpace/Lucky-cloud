package com.xy.lucky.auth.repository;

import com.xy.lucky.domain.po.ImUserDataPo;
import com.xy.lucky.domain.po.ImUserPo;

/**
 * 认证域账号与资料持久化网关（委托 Dubbo 用户服务）。
 *
 * <p>将 {@link com.xy.lucky.auth.service.impl.AuthServiceImpl} 中的 RPC 访问收口，
 * 便于替换实现、单测与后续读写分离。
 */
public interface AuthAccountRepository {

    /**
     * 查询用户展示资料（昵称、头像等）。
     *
     * @param userId 用户数字主键
     * @return 不存在时返回 null
     */
    ImUserDataPo findUserDataById(Long userId);

    /**
     * 查询账号行（含密码哈希等敏感字段，仅限认证域使用）。
     */
    ImUserPo findAccountById(Long userId);

    /**
     * 更新账号行（如修改密码）。
     *
     * @return true 表示 RPC 返回更新成功
     */
    boolean updateAccount(ImUserPo user);
}
