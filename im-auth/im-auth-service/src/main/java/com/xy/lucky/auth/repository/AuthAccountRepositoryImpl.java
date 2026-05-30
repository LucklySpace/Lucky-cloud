package com.xy.lucky.auth.repository;

import com.xy.lucky.domain.po.ImUserDataPo;
import com.xy.lucky.domain.po.ImUserPo;
import com.xy.lucky.rpc.api.database.user.ImUserDataDubboService;
import com.xy.lucky.rpc.api.database.user.ImUserDubboService;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.stereotype.Repository;

/**
 * {@link AuthAccountRepository} 默认实现。
 */
@Repository
public class AuthAccountRepositoryImpl implements AuthAccountRepository {

    @DubboReference
    private ImUserDubboService imUserDubboService;

    @DubboReference
    private ImUserDataDubboService imUserDataDubboService;

    @Override
    public ImUserDataPo findUserDataById(Long userId) {
        return imUserDataDubboService.queryOne(userId);
    }

    @Override
    public ImUserPo findAccountById(Long userId) {
        return imUserDubboService.queryOne(userId);
    }

    @Override
    public boolean updateAccount(ImUserPo user) {
        return Boolean.TRUE.equals(imUserDubboService.modify(user));
    }
}
