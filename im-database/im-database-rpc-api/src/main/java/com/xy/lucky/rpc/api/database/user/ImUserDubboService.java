package com.xy.lucky.rpc.api.database.user;

import com.xy.lucky.domain.po.ImUserPo;

import java.util.List;

/**
 * 用户Dubbo服务接口
 */
public interface ImUserDubboService {

    /**
     * 获取用户列表
     */
    List<ImUserPo> queryList();

    /**
     * 获取用户信息
     */
    ImUserPo queryOne(Long userId);

    /**
     * 创建用户信息
     */
    Boolean create(ImUserPo userDataPo);

    /**
     * 批量创建用户信息
     */
    Boolean createBatch(List<ImUserPo> userDataPoList);

    /**
     * 更新用户信息
     */
    Boolean modify(ImUserPo userDataPo);

    /**
     * 删除用户信息
     */
    Boolean removeOne(Long userId);

    /**
     * 根据手机号获取用户信息
     */
    ImUserPo queryOneByMobile(String phoneNumber);
}
